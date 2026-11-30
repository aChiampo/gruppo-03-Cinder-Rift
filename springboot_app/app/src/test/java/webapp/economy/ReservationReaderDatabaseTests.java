package webapp.economy;

import java.sql.Connection;
import java.time.OffsetDateTime;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

/** Boundary and malformed-storage checks use the real F06 migration in disposable schemas. */
@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-", "app.security.password-reset-token-cleanup-cron=-"})
class ReservationReaderDatabaseTests {
    @Autowired DataSource dataSource;
    private Connection connection;
    private String schema;
    private String originalSchema;
    private JdbcClient jdbc;
    private TransactionTemplate transaction;
    private ReservationReader reader;
    private int user;
    private int other;

    @BeforeEach
    void setUp() throws Exception {
        schema = "reservation_test_" + UUID.randomUUID().toString().replace("-", "");
        connection = dataSource.getConnection();
        originalSchema = connection.getSchema();
        try (var statement = connection.createStatement()) { statement.execute("CREATE SCHEMA " + schema); }
        Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();
        connection.setSchema(schema);
        var source = new SingleConnectionDataSource(connection, true);
        jdbc = JdbcClient.create(source);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        reader = new ReservationReader(jdbc);
        user = jdbc.sql("SELECT min(id) FROM users").query(Integer.class).single();
        other = jdbc.sql("""
                INSERT INTO users (nickname, email, hash_password, id_role)
                SELECT 'Other reservation user', 'other@example.invalid', hash_password, id_role FROM users WHERE id = :user RETURNING id
                """).param("user", user).query(Integer.class).single();
        jdbc.sql("INSERT INTO inventory (id_user) VALUES (:other)").param("other", other).update();
        ReservationTestStorage.install(jdbc);
    }

    @AfterEach
    void cleanUp() throws Exception {
        if (connection != null) {
            connection.setSchema(originalSchema);
            try (var statement = connection.createStatement()) { statement.execute("DROP SCHEMA " + schema + " CASCADE"); }
            connection.close();
        }
    }

    @Test
    void expirationEqualityIsExcludedUsingOneFixedDatabaseCutoff() {
        var cutoff = now();
        ReservationTestStorage.hold(jdbc, user, other, 100, cutoff.minusSeconds(1));
        ReservationTestStorage.hold(jdbc, user, other, 200, cutoff);
        ReservationTestStorage.hold(jdbc, user, other, 300, cutoff.plusSeconds(1));
        assertThat(readAt(cutoff)).isEqualTo(300);
    }

    @Test
    void acceptedResponderHoldReservesTheRespondersScaglie() {
        var cutoff = now();
        ReservationTestStorage.hold(jdbc, other, user, 250, cutoff.plusHours(1));
        jdbc.sql("UPDATE current_negotiations SET p_acceptance = false, r_acceptance = true, current_r_token_offer = 250").update();
        jdbc.sql("UPDATE trade_token_reservations SET id_user = :user").param("user", user).update();
        assertThat(readAt(cutoff)).isEqualTo(250);
    }

    @Test
    void summationCannotWrapLongIntoAnUnreservedBalance() {
        var cutoff = now();
        ReservationTestStorage.hold(jdbc, user, other, Long.MAX_VALUE, cutoff.plusHours(1));
        ReservationTestStorage.hold(jdbc, user, other, 1, cutoff.plusHours(1));
        assertThatThrownBy(() -> readAt(cutoff)).isInstanceOf(EconomyFailure.class)
                .extracting(failure -> ((EconomyFailure) failure).code()).isEqualTo("RESERVATION_STATE_INVALID");
    }

    @Test
    void malformedStorageErrorsDoNotBecomeZeroReservations() {
        jdbc.sql("ALTER TABLE trade_token_reservations DROP COLUMN token_amount").update();
        assertThatThrownBy(() -> readAt(now())).isInstanceOf(DataAccessException.class);
    }

    @Test
    void storagePresenceIsNotCachedWhenF06IsInstalledLater() {
        ReservationTestStorage.remove(jdbc);
        assertThat(readAt(now())).isZero();
        ReservationTestStorage.install(jdbc);
        var cutoff = now();
        ReservationTestStorage.hold(jdbc, user, other, 100, cutoff.plusHours(1));
        assertThat(readAt(cutoff)).isEqualTo(100);
    }

    @Test
    void cardAndMonetaryAvailabilityShareACutoffAndDoNotChangePossession() {
        var cutoff = now();
        var key = cardHold(cutoff.plusHours(1));
        var available = validateAt(cutoff);
        assertThat(available.scaglie()).isEqualTo(900);
        assertThat(available.copies(key)).isEqualTo(3);
        assertThat(available.reservations().copies(key)).isEqualTo(2);
        assertThat(available.copies(new webapp.deck.CardArtworkKey(Integer.MAX_VALUE, Integer.MAX_VALUE))).isZero();
        assertThat(jdbc.sql("SELECT owned_replica FROM collections WHERE id_user = :user AND id_card = :card AND id_card_art = :art")
                .param("user", user).param("card", key.cardId()).param("art", key.cardArtId()).query(Integer.class).single()).isEqualTo(10);
    }

    @Test
    void multipleNegotiationsAggregateTheSameVariantAndMoney() {
        var cutoff = now();
        var key = cardHold(cutoff.plusHours(1));
        cardHold(cutoff.plusHours(2));
        var result = validateAt(cutoff);
        assertThat(result.scaglie()).isEqualTo(800);
        assertThat(result.copies(key)).isEqualTo(1);
    }

    @Test
    void cardHoldExpirationEqualityIsExcluded() {
        var cutoff = now();
        cardHold(cutoff);
        assertThat(validateAt(cutoff).reservations().cards()).isEmpty();
    }

    @Test
    void acceptedEmptyOfferNeedsNoHoldRows() {
        var cutoff = now();
        int n = ReservationTestStorage.hold(jdbc, user, other, 100, cutoff.plusHours(1));
        jdbc.sql("DELETE FROM trade_token_reservations WHERE negotiation_id = :n").param("n", n).update();
        jdbc.sql("UPDATE current_negotiations SET current_p_token_offer = 0 WHERE id = :n").param("n", n).update();
        assertThat(readAt(cutoff)).isZero();
    }

    @Test
    void responderCardHoldUsesTheRespondersExactOffer() {
        var cutoff = now();
        var key = cardHold(cutoff.plusHours(1));
        jdbc.sql("UPDATE current_negotiations SET publisher_id = :other, responder_id = :user, p_acceptance = false, r_acceptance = true, current_r_token_offer = current_p_token_offer, current_r_cards_offer = current_p_cards_offer")
                .param("user", user).param("other", other).update();
        jdbc.sql("UPDATE original_announces SET publisher_id = :other").param("other", other).update();
        assertThat(validateAt(cutoff).reservations().copies(key)).isEqualTo(2);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
        "cardMissing", "cardExtra", "cardQuantity", "cardVersion", "cardExpiry", "cardExpiredEarly",
        "cardWrongOwner", "unaccepted", "negativeTokens", "tokenMissing", "tokenVersion", "tokenExpiry",
        "wrongPublisher", "sameParticipants", "privateMismatch", "negotiableMismatch", "terminal",
        "malformedOffer", "duplicateOffer", "fractionalQuantity", "unknownProperty", "tooManyCopies",
        "uncoveredMoney", "uncoveredCards", "missingCollection", "zeroTokenHold"})
    void inconsistentReservationsNeverBecomeFreeResources(String corruption) {
        var cutoff = now();
        cardHold(cutoff.plusHours(1));
        String sql = switch (corruption) {
            case "cardMissing" -> "DELETE FROM trade_card_reservations";
            case "cardExtra" -> "UPDATE current_negotiations SET current_p_cards_offer = '[]'";
            case "cardQuantity" -> "UPDATE trade_card_reservations SET quantity = 1";
            case "cardVersion" -> "UPDATE trade_card_reservations SET offer_version = 2";
            case "cardExpiry" -> "UPDATE trade_card_reservations SET expires_at = expires_at + interval '1 second'";
            case "cardExpiredEarly" -> "UPDATE trade_card_reservations SET expires_at = now() - interval '1 hour'";
            case "cardWrongOwner" -> "UPDATE trade_card_reservations SET id_user = " + other;
            case "unaccepted" -> "UPDATE current_negotiations SET p_acceptance = false";
            case "negativeTokens" -> "UPDATE current_negotiations SET current_p_token_offer = -1";
            case "tokenMissing" -> "DELETE FROM trade_token_reservations";
            case "tokenVersion" -> "UPDATE trade_token_reservations SET offer_version = 2";
            case "tokenExpiry" -> "UPDATE trade_token_reservations SET expires_at = now() - interval '1 hour'";
            case "wrongPublisher" -> "UPDATE original_announces SET publisher_id = " + other;
            case "sameParticipants" -> "UPDATE current_negotiations SET responder_id = publisher_id";
            case "privateMismatch" -> "UPDATE current_negotiations SET is_private = true";
            case "negotiableMismatch" -> "UPDATE current_negotiations SET is_negotiable = false";
            case "terminal" -> "UPDATE original_announces SET status = 'COMPLETED'";
            case "malformedOffer" -> "UPDATE current_negotiations SET current_p_cards_offer = '{}'";
            case "duplicateOffer" -> "UPDATE current_negotiations SET current_p_cards_offer = current_p_cards_offer || current_p_cards_offer";
            case "fractionalQuantity" -> "UPDATE current_negotiations SET current_p_cards_offer = jsonb_set(current_p_cards_offer, '{0,quantity}', '1.5')";
            case "unknownProperty" -> "UPDATE current_negotiations SET current_p_cards_offer = jsonb_set(current_p_cards_offer, '{0,extra}', '1')";
            case "tooManyCopies" -> "UPDATE current_negotiations SET current_p_cards_offer = jsonb_set(current_p_cards_offer, '{0,quantity}', '100')";
            case "uncoveredMoney" -> "UPDATE inventory SET cobalt_shards = 99 WHERE id_user = " + user;
            case "uncoveredCards" -> "UPDATE collections SET tradable_replica = 1 WHERE id_user = " + user;
            case "missingCollection" -> "DELETE FROM collections WHERE id_user = " + user;
            default -> "UPDATE trade_token_reservations SET token_amount = 0";
        };
        jdbc.sql(sql).update();
        assertThatThrownBy(() -> validateAt(cutoff)).isInstanceOf(EconomyFailure.class)
                .extracting(failure -> ((EconomyFailure) failure).code()).isEqualTo("RESERVATION_STATE_INVALID");
    }

    @Test
    void absentAndPartialCardStorageAreDistinguished() {
        jdbc.sql("DROP TABLE trade_card_reservations").update();
        assertThatThrownBy(() -> readAt(now())).isInstanceOf(EconomyFailure.class)
                .extracting(f -> ((EconomyFailure) f).status()).isEqualTo(503);
    }

    @Test
    void missingMandatoryInventoryIsAnInternalErrorRatherThanFreeAvailability() {
        jdbc.sql("DELETE FROM inventory WHERE id_user = :user").param("user", user).update();
        assertThatThrownBy(() -> validateAt(now())).isInstanceOf(EconomyFailure.class)
                .extracting(f -> ((EconomyFailure) f).code()).isEqualTo("INTERNAL_ERROR");
    }

    @Test
    void reductionCannotLeaveLiveHoldsUncovered() {
        var cutoff = now();
        var key = cardHold(cutoff.plusHours(1));
        transaction.executeWithoutResult(status -> {
            var result = validateAt(cutoff);
            var validation = new ReservationValidationService(jdbc, reader);
            validation.requireCovered(2, result.reservations().copies(key));
            assertThatThrownBy(() -> validation.requireCovered(1, result.reservations().copies(key)))
                    .isInstanceOf(EconomyFailure.class);
        });
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"valid", "money", "cards", "absent", "negative", "quantity", "empty"})
    void newReservationsUseNetAvailabilityAndCanonicalLimits(String scenario) {
        var cutoff = now();
        var key = cardHold(cutoff.plusHours(1));
        transaction.executeWithoutResult(status -> {
            var available = validateAt(cutoff);
            var validation = new ReservationValidationService(jdbc, reader);
            long money = scenario.equals("money") ? 901 : scenario.equals("negative") ? -1 : 900;
            var cards = scenario.equals("empty") ? java.util.Map.<webapp.deck.CardArtworkKey, Integer>of()
                    : java.util.Map.of(scenario.equals("absent") ? new webapp.deck.CardArtworkKey(Integer.MAX_VALUE, Integer.MAX_VALUE) : key,
                        scenario.equals("quantity") ? 100 : scenario.equals("cards") ? 4 : 3);
            Runnable action = () -> validation.requireAvailable(available, money, cards);
            if (scenario.equals("valid") || scenario.equals("empty")) action.run();
            else assertThatThrownBy(action::run).isInstanceOf(EconomyFailure.class)
                    .extracting(f -> ((EconomyFailure) f).code()).isEqualTo(
                        scenario.equals("negative") || scenario.equals("quantity") ? "VALIDATION_FAILED"
                        : scenario.equals("money") ? "INSUFFICIENT_SCAGLIE" : "INSUFFICIENT_TRADABLE_COPIES");
        });
    }

    private webapp.deck.CardArtworkKey cardHold(OffsetDateTime expires) {
        int n = ReservationTestStorage.hold(jdbc, user, other, 100, expires);
        var key = jdbc.sql("SELECT id_card, id_art FROM cards_arts ORDER BY id_card, id_art LIMIT 1")
                .query((r, i) -> new webapp.deck.CardArtworkKey(r.getInt(1), r.getInt(2))).single();
        jdbc.sql("UPDATE inventory SET cobalt_shards = 1000 WHERE id_user = :user").param("user", user).update();
        jdbc.sql("INSERT INTO collections VALUES (:user, :card, :art, 10, 5) ON CONFLICT (id_user, id_card, id_card_art) DO UPDATE SET owned_replica = 10, tradable_replica = 5")
                .param("user", user).param("card", key.cardId()).param("art", key.cardArtId()).update();
        String offer = "[{\"cardId\":" + key.cardId() + ",\"cardArtId\":" + key.cardArtId() + ",\"quantity\":2}]";
        jdbc.sql("UPDATE current_negotiations SET current_p_cards_offer = CAST(:offer AS jsonb) WHERE id = :n")
                .param("offer", offer).param("n", n).update();
        jdbc.sql("INSERT INTO trade_card_reservations (negotiation_id, id_user, id_card, id_card_art, offer_version, quantity, expires_at) VALUES (:n, :user, :card, :art, 1, 2, :expires)")
                .param("n", n).param("user", user).param("card", key.cardId()).param("art", key.cardArtId()).param("expires", expires).update();
        return key;
    }

    private ReservationValidationService.Availability validateAt(OffsetDateTime cutoff) {
        return transaction.execute(status -> {
            var locks = new webapp.locking.TransactionLocks(jdbc);
            locks.catalogUse();
            var users = java.util.List.of(user);
            locks.users(users);
            locks.inventories(users);
            locks.collections(users);
            locks.holds(users);
            return new ReservationValidationService(jdbc, reader).validate(user, cutoff);
        });
    }

    private OffsetDateTime now() { return jdbc.sql("SELECT clock_timestamp()").query(OffsetDateTime.class).single(); }
    private long readAt(OffsetDateTime cutoff) {
        return transaction.execute(status -> {
            var locks = new webapp.locking.TransactionLocks(jdbc);
            locks.catalogUse();
            locks.users(java.util.List.of(user));
            return reader.reservedScaglie(user, cutoff);
        });
    }
}
