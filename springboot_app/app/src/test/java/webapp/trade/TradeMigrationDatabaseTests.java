package webapp.trade;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.*;

/** Real Flyway installation and relational lifecycle checks in disposable PostgreSQL schemas. */
@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
class TradeMigrationDatabaseTests {
    @Autowired private DataSource dataSource;
    private Connection connection;
    private String schema;
    private String originalSchema;
    private JdbcClient jdbc;
    private int publisher;
    private int responder;
    private int announcement;
    private int negotiation;

    @BeforeEach
    void createSchema() throws Exception {
        schema = "trades_test_" + UUID.randomUUID().toString().replace("-", "");
        connection = dataSource.getConnection();
        originalSchema = connection.getSchema();
        try (var statement = connection.createStatement()) { statement.execute("CREATE SCHEMA " + schema); }
        connection.setSchema(schema);
        jdbc = JdbcClient.create(new SingleConnectionDataSource(connection, true));
    }

    @AfterEach
    void removeSchema() throws Exception {
        if (connection != null) {
            try {
                connection.setSchema(originalSchema);
                try (var statement = connection.createStatement()) {
                    statement.execute("DROP SCHEMA " + schema + " CASCADE");
                }
            } finally { connection.close(); }
        }
    }

    private Flyway target(String version) {
        return Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).target(version).load();
    }

    @Test
    void installsFromEmptySchemaWithoutOccupyingIntermediateVersionsAndValidatesOnRestart() {
        var flyway = target("latest");
        assertThat(flyway.getConfiguration().isOutOfOrder()).isFalse();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(16);
        assertThat(jdbc.sql("SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank")
                .query(String.class).list()).containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "11", "12", "13", "14", "15", "16", "18", "19");
        for (String table : new String[]{"original_announces", "current_negotiations", "trades_completed",
                "trade_token_reservations", "trade_card_reservations"}) {
            assertThat(jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single()).isZero();
        }
        flyway.validate();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    @Test
    void upgradesV16WithoutChangingExistingPlayersCatalogCollectionOrMigrationChecksums() {
        target("16").migrate();
        jdbc.sql("UPDATE inventory SET cobalt_shards = 125, scraps = 7").update();
        String before = existingData();
        var checksums = jdbc.sql("SELECT version || ':' || checksum FROM flyway_schema_history ORDER BY installed_rank")
                .query(String.class).list();
        assertThat(target("18").migrate().migrationsExecuted).isEqualTo(1);
        assertThat(existingData()).isEqualTo(before);
        assertThat(jdbc.sql("SELECT version || ':' || checksum FROM flyway_schema_history WHERE version <> '18' ORDER BY installed_rank")
                .query(String.class).list()).isEqualTo(checksums);
        assertThat(target("18").migrate().migrationsExecuted).isZero();
    }

    @Test
    void suppliesDocumentedDefaultsAndGeneratesOnlyStandaloneIdentifiers() {
        fixtures();
        complete();
        reserve();
        assertThat(jdbc.sql("""
                SELECT original_p_cards_offer = '[]'::jsonb AND original_r_cards_offer = '[]'::jsonb
                    AND original_p_token_offer = 0 AND original_r_token_offer = 0
                    AND expires_at = created_at + interval '2 days' AND created_at <= clock_timestamp()
                FROM original_announces
                """).query(Boolean.class).single()).isTrue();
        assertThat(jdbc.sql("""
                SELECT current_p_cards_offer = '[]'::jsonb AND current_r_cards_offer = '[]'::jsonb
                    AND current_p_token_offer = 0 AND current_r_token_offer = 0
                    AND offer_version = 1 AND NOT p_acceptance AND NOT r_acceptance FROM current_negotiations
                """).query(Boolean.class).single()).isTrue();
        assertThat(jdbc.sql("""
                SELECT final_p_cards_offer = '[]'::jsonb AND final_r_cards_offer = '[]'::jsonb
                    AND final_p_token_offer = 0 AND final_r_token_offer = 0
                    AND created_at = completed_at AND completed_at <= clock_timestamp() FROM trades_completed
                """).query(Boolean.class).single()).isTrue();
        assertThat(jdbc.sql("""
                SELECT count(*) FROM information_schema.columns WHERE table_schema = :schema
                    AND table_name IN ('original_announces', 'current_negotiations', 'trades_completed',
                        'trade_token_reservations', 'trade_card_reservations') AND is_nullable = 'YES'
                """).param("schema", schema).query(Long.class).single()).isZero();
        assertThat(jdbc.sql("""
                SELECT table_name || '.' || column_name FROM information_schema.columns
                WHERE table_schema = :schema AND is_identity = 'YES' AND table_name IN
                    ('original_announces', 'current_negotiations', 'trades_completed',
                     'trade_token_reservations', 'trade_card_reservations') ORDER BY table_name
                """).param("schema", schema).query(String.class).list())
                .containsExactly("current_negotiations.id", "original_announces.id", "trades_completed.id");
        for (String table : new String[]{"trade_token_reservations", "trade_card_reservations"}) {
            assertThat(jdbc.sql("SELECT bool_and(created_at <= clock_timestamp()) FROM " + table)
                    .query(Boolean.class).single()).isTrue();
        }
    }

    @Test
    void enforcesStatusDomainAndOneNegotiationAndCompletionPerAnnouncement() {
        fixtures();
        for (String status : new String[]{"PUBLISHED", "PENDING", "EXPIRED", "COMPLETED", "CANCELLED"}) {
            jdbc.sql("UPDATE original_announces SET status = :status").param("status", status).update();
        }
        rejects("UPDATE original_announces SET status = 'published'", "23514", "original_announces_status_check");
        rejects("INSERT INTO current_negotiations (announce_id, publisher_id, responder_id, is_private, is_negotiable) "
                + "SELECT announce_id, publisher_id, responder_id, is_private, is_negotiable FROM current_negotiations",
                "23505", "current_negotiations_announce_id_key");
        complete();
        rejects("INSERT INTO trades_completed (announce_id, publisher_id, responder_id, is_private) "
                + "SELECT announce_id, publisher_id, responder_id, is_private FROM trades_completed",
                "23505", "trades_completed_announce_id_key");
    }

    @ParameterizedTest
    @CsvSource({
        "original_announces,publisher_id,original_announces_publisher_id_fk",
        "current_negotiations,announce_id,current_negotiations_announce_id_fk",
        "current_negotiations,publisher_id,current_negotiations_publisher_id_fk",
        "current_negotiations,responder_id,current_negotiations_responder_id_fk",
        "trades_completed,publisher_id,trades_completed_publisher_id_fk",
        "trades_completed,responder_id,trades_completed_responder_id_fk",
        "trade_token_reservations,negotiation_id,trade_token_reservations_negotiation_fk",
        "trade_token_reservations,id_user,trade_token_reservations_inventory_fk",
        "trade_card_reservations,negotiation_id,trade_card_reservations_negotiation_fk",
        "trade_card_reservations,id_user,trade_card_reservations_user_fk",
        "trade_card_reservations,id_card_art,trade_card_reservations_art_fk"
    })
    void rejectsDanglingForeignKeys(String table, String column, String constraint) {
        fixtures();
        complete();
        reserve();
        rejects("UPDATE " + table + " SET " + column + " = 2147483647", "23503", constraint);
    }

    @ParameterizedTest
    @CsvSource({"original_announces,original_p_cards_offer", "original_announces,original_r_token_offer",
        "original_announces,is_private", "current_negotiations,offer_version", "current_negotiations,p_acceptance",
        "trades_completed,announce_id", "trade_token_reservations,expires_at", "trade_card_reservations,quantity"})
    void rejectsNullRequiredValues(String table, String column) {
        fixtures();
        complete();
        reserve();
        rejects("UPDATE " + table + " SET " + column + " = NULL", "23502", column);
    }

    @Test
    void reservationsReferenceInventoryOwnerAndExactArtworkWithoutDependingOnCollectionRows() {
        fixtures();
        reserve();
        int otherArt = jdbc.sql("SELECT id_art FROM cards_arts WHERE id_card <> (SELECT min(id) FROM cards) LIMIT 1")
                .query(Integer.class).single();
        rejects("UPDATE trade_card_reservations SET id_card_art = " + otherArt,
                "23503", "trade_card_reservations_art_fk");
        jdbc.sql("DELETE FROM inventory WHERE id_user = :id").param("id", responder).update();
        rejects("UPDATE trade_token_reservations SET id_user = " + responder,
                "23503", "trade_token_reservations_inventory_fk");
        jdbc.sql("DELETE FROM collections WHERE id_user = :id").param("id", publisher).update();
        assertThat(count("trade_card_reservations")).isEqualTo(1);
        rejects("DELETE FROM cards_arts WHERE id_art = (SELECT id_card_art FROM trade_card_reservations)",
                "23503", "trade_card_reservations_art_fk");
    }

    @Test
    void reservationKeysAllowDistinctOwnersVariantsAndNegotiationsButRejectDuplicates() {
        fixtures();
        reserve();
        rejects("INSERT INTO trade_token_reservations SELECT * FROM trade_token_reservations",
                "23505", "trade_token_reservations_pkey");
        rejects("INSERT INTO trade_card_reservations SELECT * FROM trade_card_reservations",
                "23505", "trade_card_reservations_pkey");
        jdbc.sql("INSERT INTO trade_token_reservations SELECT negotiation_id, :other, offer_version, token_amount, created_at, expires_at FROM trade_token_reservations")
                .param("other", responder).update();
        jdbc.sql("INSERT INTO trade_card_reservations SELECT negotiation_id, :other, id_card, id_card_art, offer_version, quantity, created_at, expires_at FROM trade_card_reservations")
                .param("other", responder).update();
        jdbc.sql("""
                INSERT INTO trade_card_reservations
                SELECT :negotiation, :owner, id_card, id_art, 1, 1, now(), now() + interval '2 days'
                FROM cards_arts WHERE id_card <> (SELECT min(id) FROM cards) LIMIT 1
                """).param("negotiation", negotiation).param("owner", publisher).update();
        int second = createNegotiation(createAnnouncement());
        reserve(second);
        assertThat(count("trade_token_reservations")).isEqualTo(3);
        assertThat(count("trade_card_reservations")).isEqualTo(4);
    }

    @Test
    void deletingNegotiationCascadesOnlyItsReservationsAndAnnouncementDeletionRequiresExplicitCleanup() {
        fixtures();
        long collectionRows = count("collections");
        reserve();
        int second = createNegotiation(createAnnouncement());
        reserve(second);
        rejects("DELETE FROM original_announces WHERE id = " + announcement,
                "23503", "current_negotiations_announce_id_fk");
        jdbc.sql("DELETE FROM current_negotiations WHERE id = :id").param("id", negotiation).update();
        assertThat(jdbc.sql("SELECT negotiation_id FROM trade_token_reservations").query(Integer.class).list()).containsExactly(second);
        assertThat(jdbc.sql("SELECT negotiation_id FROM trade_card_reservations").query(Integer.class).list()).containsExactly(second);
        assertThat(count("original_announces")).isEqualTo(2);
        jdbc.sql("DELETE FROM original_announces WHERE id = :id").param("id", announcement).update();
        assertThat(count("current_negotiations")).isEqualTo(1);
        assertThat(count("inventory")).isEqualTo(2);
        assertThat(count("collections")).isEqualTo(collectionRows);
    }

    @Test
    void completedSnapshotSurvivesNegotiationAndAnnouncementDeletionAndAccountSoftDelete() {
        fixtures();
        complete();
        jdbc.sql("""
                UPDATE trades_completed SET final_p_cards_offer = '[{"cardId":1,"cardArtId":1,"quantity":2}]',
                    final_p_token_offer = 3000000000, final_r_token_offer = 42
                """).update();
        String snapshot = jdbc.sql("SELECT row_to_json(t)::text FROM trades_completed t").query(String.class).single();
        jdbc.sql("DELETE FROM current_negotiations").update();
        jdbc.sql("DELETE FROM original_announces").update();
        jdbc.sql("UPDATE users SET is_deleted = true").update();
        assertThat(jdbc.sql("SELECT row_to_json(t)::text FROM trades_completed t").query(String.class).single()).isEqualTo(snapshot);
        // A historical ID remains usable even when its announcement no longer exists.
        rejects("INSERT INTO trades_completed (announce_id, publisher_id, responder_id, is_private) VALUES ("
                + announcement + "," + publisher + "," + responder + ",false)", "23505", "trades_completed_announce_id_key");
        assertThat(jdbc.sql("SELECT count(*) FROM pg_constraint WHERE conrelid = 'trades_completed'::regclass AND contype = 'f'")
                .query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void installsAvailabilityAndExpiryIndexesInDocumentedColumnOrder() {
        target("18").migrate();
        assertThat(jdbc.sql("""
                SELECT tablename || ':' || substring(indexdef FROM '\\((.*)\\)') FROM pg_indexes
                WHERE schemaname = :schema AND tablename IN
                    ('original_announces', 'trade_token_reservations', 'trade_card_reservations')
                    AND indexdef NOT LIKE 'CREATE UNIQUE%' ORDER BY tablename, indexdef
                """).param("schema", schema).query(String.class).list()).containsExactlyInAnyOrder(
                "original_announces:expires_at", "trade_token_reservations:id_user, expires_at",
                "trade_token_reservations:expires_at", "trade_card_reservations:id_user, id_card, id_card_art, expires_at",
                "trade_card_reservations:expires_at");
    }

    private void fixtures() {
        target("18").migrate();
        publisher = jdbc.sql("SELECT min(id) FROM users").query(Integer.class).single();
        responder = jdbc.sql("""
                INSERT INTO users (nickname, email, hash_password, id_role)
                SELECT 'Trade responder', 'trade-responder@example.invalid', hash_password, id_role FROM users WHERE id = :id RETURNING id
                """).param("id", publisher).query(Integer.class).single();
        jdbc.sql("INSERT INTO inventory (id_user) VALUES (:id)").param("id", responder).update();
        announcement = createAnnouncement();
        negotiation = createNegotiation(announcement);
    }

    private int createAnnouncement() {
        return jdbc.sql("INSERT INTO original_announces (publisher_id, status, is_private, is_negotiable) VALUES (:id, 'PENDING', false, true) RETURNING id")
                .param("id", publisher).query(Integer.class).single();
    }

    private int createNegotiation(int announce) {
        return jdbc.sql("INSERT INTO current_negotiations (announce_id, publisher_id, responder_id, is_private, is_negotiable) VALUES (:announce, :publisher, :responder, false, true) RETURNING id")
                .param("announce", announce).param("publisher", publisher).param("responder", responder).query(Integer.class).single();
    }

    private void complete() {
        jdbc.sql("INSERT INTO trades_completed (announce_id, publisher_id, responder_id, is_private) VALUES (:announce, :publisher, :responder, false)")
                .param("announce", announcement).param("publisher", publisher).param("responder", responder).update();
    }

    private void reserve() { reserve(negotiation); }

    private void reserve(int id) {
        jdbc.sql("INSERT INTO trade_token_reservations (negotiation_id, id_user, offer_version, token_amount, expires_at) SELECT :id, :owner, 1, 10, expires_at FROM original_announces WHERE id = (SELECT announce_id FROM current_negotiations WHERE id = :id)")
                .param("id", id).param("owner", publisher).update();
        jdbc.sql("INSERT INTO trade_card_reservations (negotiation_id, id_user, id_card, id_card_art, offer_version, quantity, expires_at) SELECT :id, :owner, id_card, id_art, 1, 1, now() + interval '2 days' FROM cards_arts ORDER BY id_card LIMIT 1")
                .param("id", id).param("owner", publisher).update();
    }

    private long count(String table) { return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single(); }

    private void rejects(String sql, String sqlState, String constraint) {
        assertThatExceptionOfType(DataAccessException.class).isThrownBy(() -> jdbc.sql(sql).update()).satisfies(failure -> {
            assertThat(failure.getMostSpecificCause()).isInstanceOf(SQLException.class).hasMessageContaining(constraint);
            assertThat(((SQLException) failure.getMostSpecificCause()).getSQLState()).isEqualTo(sqlState);
        });
    }

    private String existingData() {
        return jdbc.sql("""
                SELECT jsonb_build_object('users', (SELECT jsonb_agg(to_jsonb(t)) FROM users t),
                    'inventory', (SELECT jsonb_agg(to_jsonb(t)) FROM inventory t),
                    'cards', (SELECT jsonb_agg(to_jsonb(t)) FROM cards t),
                    'arts', (SELECT jsonb_agg(to_jsonb(t)) FROM cards_arts t),
                    'collections', (SELECT jsonb_agg(to_jsonb(t)) FROM collections t))::text
                """).query(String.class).single();
    }
}
