package webapp.economy;

import java.sql.Connection;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import webapp.locking.LockUnavailable;
import webapp.locking.TransactionLocks;
import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** Independent PostgreSQL sessions verify actual lock scope, compatibility and rollback. */
@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-", "app.security.password-reset-token-cleanup-cron=-"})
class TransactionLocksDatabaseTests {
    @Autowired DataSource dataSource;
    @Autowired JdbcClient jdbc;
    @Autowired TransactionLocks locks;
    @Autowired ReservationValidationService validation;
    @Autowired PlatformTransactionManager manager;
    @Autowired webapp.card.CardCatalogService catalog;
    @Autowired webapp.collection.CollectionService collection;
    @Autowired webapp.card.CardManagementService cardManagement;
    @Autowired webapp.deck.DeckService decks;
    @Autowired webapp.pack.PackService packs;
    @Autowired webapp.pack.PackOpeningService opening;
    @Autowired webapp.pack.PackPurchaseService purchasing;
    @Autowired DebitService debit;
    private int user;
    private int other;

    @BeforeEach
    void fixture() {
        user = user();
        other = user();
    }

    @org.junit.jupiter.api.AfterEach
    void cleanup() {
        jdbc.sql("DELETE FROM current_negotiations WHERE publisher_id IN (:users) OR responder_id IN (:users)")
                .param("users", List.of(user, other)).update();
        jdbc.sql("DELETE FROM original_announces WHERE publisher_id IN (:users)").param("users", List.of(user, other)).update();
        jdbc.sql("DELETE FROM decks WHERE id_user IN (:users)").param("users", List.of(user, other)).update();
        jdbc.sql("DELETE FROM collections WHERE id_user IN (:users)").param("users", List.of(user, other)).update();
        jdbc.sql("DELETE FROM inventory WHERE id_user IN (:users)").param("users", List.of(user, other)).update();
        jdbc.sql("DELETE FROM users WHERE id IN (:users)").param("users", List.of(user, other)).update();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void catalogGuardIsReleasedOnCommitAndRollback(boolean rollback) throws Exception {
        tx().executeWithoutResult(status -> {
            locks.catalogUse();
            assertThat(externalTry(true)).isFalse();
            assertThat(externalTry(false)).isTrue();
            if (rollback) status.setRollbackOnly();
        });
        assertThat(externalTry(true)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void exclusiveCatalogGuardRejectsBothKindsOfConcurrentAcquisition(boolean exclusive) throws Exception {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            execute(connection, "SELECT pg_advisory_xact_lock(1806, 0)");
            assertTimeoutPreemptively(Duration.ofSeconds(3), () ->
                    assertThatThrownBy(() -> tx().executeWithoutResult(status -> {
                        if (exclusive) locks.catalogChange(); else locks.catalogUse();
                    })).isInstanceOf(LockUnavailable.class));
            connection.rollback();
        }
        tx().executeWithoutResult(status -> locks.catalogChange());
    }

    @Test
    void exclusiveChangeRejectsAConcurrentSharedCatalogUser() throws Exception {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            execute(connection, "SELECT pg_advisory_xact_lock_shared(1806, 0)");
            assertThatThrownBy(() -> tx().executeWithoutResult(status -> locks.catalogChange()))
                    .isInstanceOf(LockUnavailable.class);
            tx().executeWithoutResult(status -> locks.catalogUse());
            connection.rollback();
        }
    }

    @Test
    void transactionGuardCannotEscapeIntoAutocommit() {
        assertThatThrownBy(locks::catalogUse).isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
        assertThatThrownBy(() -> validation.validate(user, java.time.OffsetDateTime.now()))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
    }

    @Test
    void sortedUsersAndFailureRollBackEarlierLocksAndWrites() throws Exception {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            execute(connection, "SELECT id FROM users WHERE id = " + other + " FOR UPDATE");
            assertTimeoutPreemptively(Duration.ofSeconds(3), () ->
                    assertThatThrownBy(() -> tx().executeWithoutResult(status -> {
                        locks.catalogUse();
                        jdbc.sql("UPDATE inventory SET cobalt_shards = 7 WHERE id_user = :user").param("user", user).update();
                        locks.users(List.of(other, user, user));
                    })).isInstanceOf(LockUnavailable.class));
            execute(connection, "SELECT id FROM users WHERE id = " + user + " FOR UPDATE NOWAIT");
            assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :user")
                    .param("user", user).query(Integer.class).single()).isZero();
            connection.rollback();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"inventory", "collection", "tokens", "cards", "announcement", "negotiation", "deck"})
    void resourceConflictsAbortWithoutWaiting(String resource) throws Exception {
        int negotiation = ReservationTestStorage.hold(jdbc, user, other, 10, java.time.OffsetDateTime.now().plusHours(1));
        int announce = jdbc.sql("SELECT announce_id FROM current_negotiations WHERE id = :id")
                .param("id", negotiation).query(Integer.class).single();
        int deck = jdbc.sql("INSERT INTO decks (id_user) VALUES (:user) RETURNING id")
                .param("user", user).query(Integer.class).single();
        var key = jdbc.sql("SELECT id_card, id_art FROM cards_arts LIMIT 1")
                .query((r, i) -> new webapp.deck.CardArtworkKey(r.getInt(1), r.getInt(2))).single();
        jdbc.sql("INSERT INTO collections VALUES (:user, :card, :art, 2, 2)")
                .param("user", user).param("card", key.cardId()).param("art", key.cardArtId()).update();
        jdbc.sql("INSERT INTO trade_card_reservations (negotiation_id, id_user, id_card, id_card_art, offer_version, quantity, expires_at) SELECT :id, :user, :card, :art, 1, 1, expires_at FROM original_announces WHERE id = :announce")
                .param("id", negotiation).param("user", user).param("card", key.cardId()).param("art", key.cardArtId()).param("announce", announce).update();
        String sql = switch (resource) {
            case "inventory" -> "SELECT id FROM inventory WHERE id_user = " + user;
            case "collection" -> "SELECT id_user FROM collections WHERE id_user = " + user;
            case "tokens" -> "SELECT id_user FROM trade_token_reservations WHERE negotiation_id = " + negotiation;
            case "cards" -> "SELECT id_user FROM trade_card_reservations WHERE negotiation_id = " + negotiation;
            case "announcement" -> "SELECT id FROM original_announces WHERE id = " + announce;
            case "negotiation" -> "SELECT id FROM current_negotiations WHERE id = " + negotiation;
            default -> "SELECT id FROM decks WHERE id = " + deck;
        };
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            execute(connection, sql + " FOR UPDATE");
            assertTimeoutPreemptively(Duration.ofSeconds(3), () ->
                    assertThatThrownBy(() -> tx().executeWithoutResult(status -> {
                        locks.catalogUse();
                        locks.users(List.of(other, user));
                        switch (resource) {
                            case "inventory" -> locks.inventories(List.of(user));
                            case "collection" -> locks.collections(List.of(user));
                            case "tokens", "cards" -> locks.holds(List.of(user));
                            case "announcement" -> locks.announcements(List.of(announce));
                            case "negotiation" -> locks.negotiations(List.of(negotiation));
                            default -> locks.decks(List.of(deck));
                        }
                    })).isInstanceOf(LockUnavailable.class));
            connection.rollback();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"cardRead", "collectionRead", "deckWrite", "packRead", "packWrite", "cardWrite", "opening", "purchase", "debit"})
    void existingServicesParticipateInTheCatalogGuard(String service) throws Exception {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            execute(connection, "SELECT pg_advisory_xact_lock(1806, 0)");
            assertTimeoutPreemptively(Duration.ofSeconds(3), () -> assertThatThrownBy(() -> {
                switch (service) {
                    case "cardRead" -> catalog.findById(1);
                    case "collectionRead" -> collection.findOwnCollectionItem(user, 1, 1);
                    case "deckWrite" -> decks.createDeck(user);
                    case "packRead" -> packs.get(1);
                    case "packWrite" -> packs.delete(1);
                    case "cardWrite" -> cardManagement.delete(1);
                    case "opening" -> opening.open(user, new webapp.pack.OpenPacksRequest(1, 1));
                    case "purchase" -> purchasing.purchase(user, new webapp.pack.PurchasePacksRequest(1, 1));
                    default -> tx().executeWithoutResult(status -> debit.debitScaglie(user, 0));
                }
            }).isInstanceOf(LockUnavailable.class));
            connection.rollback();
        }
    }

    @Test
    void participantRereadRejectsAnIncompleteSetWithoutAddingLocks() {
        assertThatThrownBy(() -> tx().executeWithoutResult(status -> {
            locks.catalogUse();
            var participants = locks.users(List.of(user));
            locks.requireParticipants(participants, List.of(user, other));
        })).isInstanceOf(LockUnavailable.class);
        tx().executeWithoutResult(status -> {
            assertThat(jdbc.sql("SHOW transaction_isolation").query(String.class).single()).isEqualTo("read committed");
            locks.catalogUse();
            locks.requireParticipants(locks.users(List.of(other, user)), Set.of(user, other));
            assertThat(locks.cutoff()).isNotNull();
        });
    }

    private int user() {
        String name = "locks-" + UUID.randomUUID();
        int id = jdbc.sql("INSERT INTO users (nickname, email, hash_password, id_role) SELECT :name, :email, 'test-only', id FROM roles WHERE code = 'USER' RETURNING id")
                .param("name", name).param("email", name + "@example.invalid").query(Integer.class).single();
        jdbc.sql("INSERT INTO inventory (id_user) VALUES (:user)").param("user", id).update();
        return id;
    }

    private TransactionTemplate tx() { return new TransactionTemplate(manager); }
    private boolean externalTry(boolean exclusive) {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var statement = connection.createStatement(); var rows = statement.executeQuery("SELECT "
                    + (exclusive ? "pg_try_advisory_xact_lock" : "pg_try_advisory_xact_lock_shared") + "(1806, 0)")) {
                rows.next();
                boolean acquired = rows.getBoolean(1);
                connection.rollback();
                return acquired;
            }
        } catch (java.sql.SQLException failure) { throw new AssertionError(failure); }
    }
    private static void execute(Connection connection, String sql) throws java.sql.SQLException {
        try (var statement = connection.createStatement(); var result = statement.executeQuery(sql)) { result.next(); }
    }
}
