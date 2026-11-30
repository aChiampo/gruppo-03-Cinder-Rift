package webapp.economy;

import java.time.OffsetDateTime;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Uses the real F06 migration for test-only storage lifecycle and corruption scenarios. */
public final class ReservationTestStorage {
    private ReservationTestStorage() { }

    public static void install(JdbcClient jdbc) {
        if (jdbc.sql("SELECT to_regclass('original_announces') IS NOT NULL").query(Boolean.class).single()) return;
        try {
            String migration = new org.springframework.core.io.ClassPathResource(
                    "db/migration/V18__create_f06_trades_schema.sql").getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            jdbc.sql(migration).update();
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    public static int hold(JdbcClient jdbc, int owner, int other, long amount, OffsetDateTime expires) {
        int announce = jdbc.sql("""
                INSERT INTO original_announces (publisher_id, expires_at, status, is_private, is_negotiable, original_p_token_offer)
                VALUES (:owner, :expires, 'PENDING', false, true, :amount) RETURNING id
                """).param("owner", owner).param("expires", expires).param("amount", amount).query(Integer.class).single();
        int negotiation = jdbc.sql("""
                INSERT INTO current_negotiations
                    (announce_id, publisher_id, responder_id, is_private, is_negotiable, current_p_token_offer, p_acceptance)
                VALUES (:announce, :owner, :other, false, true, :amount, true) RETURNING id
                """).param("announce", announce).param("owner", owner).param("other", other).param("amount", amount)
                .query(Integer.class).single();
        jdbc.sql("INSERT INTO trade_token_reservations (negotiation_id, id_user, offer_version, token_amount, expires_at) VALUES (:id, :owner, 1, :amount, :expires)")
                .param("id", negotiation).param("owner", owner).param("amount", amount).param("expires", expires).update();
        return negotiation;
    }

    public static void remove(JdbcClient jdbc) {
        jdbc.sql("DROP TABLE IF EXISTS trade_card_reservations").update();
        jdbc.sql("DROP TABLE IF EXISTS trades_completed").update();
        jdbc.sql("DROP TABLE IF EXISTS trade_token_reservations").update();
        jdbc.sql("DROP TABLE IF EXISTS current_negotiations").update();
        jdbc.sql("DROP TABLE IF EXISTS original_announces").update();
    }
}
