package webapp.economy;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import webapp.deck.CardArtworkKey;

/** Validates exact F06 holds. Writers hold the catalog/user locks; read-only queries use a consistent snapshot. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ReservationReader {
    private final JdbcClient jdbc;
    private final JsonMapper json = JsonMapper.builder().build();

    public ReservationReader(JdbcClient jdbc) { this.jdbc = jdbc; }

    public long reservedScaglie(int userId) {
        return reservedScaglie(userId, jdbc.sql("SELECT clock_timestamp()").query(OffsetDateTime.class).single());
    }

    public long reservedScaglie(int userId, OffsetDateTime cutoff) { return read(userId, cutoff).scaglie(); }

    /** One cutoff covers both resources; missing, extra, stale or malformed live holds fail closed. */
    public Reservations read(int userId, OffsetDateTime cutoff) {
        int tables = jdbc.sql("""
                SELECT (to_regclass('trade_token_reservations') IS NOT NULL)::int
                    + (to_regclass('trade_card_reservations') IS NOT NULL)::int
                    + (to_regclass('current_negotiations') IS NOT NULL)::int
                    + (to_regclass('original_announces') IS NOT NULL)::int
                """).query(Integer.class).single();
        if (tables == 0) return new Reservations(0, Map.of());
        if (tables != 4) throw new EconomyFailure(503, "TEMPORARILY_UNAVAILABLE", "Marketplace reservation storage is incomplete.");
        // Validate the queried shape even with no live negotiations. SQL errors must not become zero holds.
        jdbc.sql("SELECT negotiation_id, id_user, token_amount, offer_version, expires_at FROM trade_token_reservations WHERE false")
                .query((r, i) -> 0).list();
        jdbc.sql("SELECT negotiation_id, id_user, id_card, id_card_art, quantity, offer_version, expires_at FROM trade_card_reservations WHERE false")
                .query((r, i) -> 0).list();
        var negotiations = jdbc.sql("""
                SELECT n.id, n.publisher_id, n.responder_id, n.offer_version,
                    n.p_acceptance, n.r_acceptance, n.current_p_token_offer, n.current_r_token_offer,
                    n.current_p_cards_offer::text, n.current_r_cards_offer::text,
                    a.expires_at, COALESCE(a.status = 'PENDING' AND a.publisher_id = n.publisher_id
                        AND n.publisher_id <> n.responder_id AND n.offer_version > 0
                        AND a.is_private = n.is_private AND a.is_negotiable = n.is_negotiable, false) AS valid
                FROM current_negotiations n LEFT JOIN original_announces a ON a.id = n.announce_id
                WHERE ((n.publisher_id = :user OR n.responder_id = :user) AND a.expires_at > :cutoff)
                    OR EXISTS (SELECT 1 FROM trade_token_reservations h WHERE h.negotiation_id = n.id
                        AND h.id_user = :user AND (h.expires_at > :cutoff OR a.expires_at > :cutoff))
                    OR EXISTS (SELECT 1 FROM trade_card_reservations h WHERE h.negotiation_id = n.id
                        AND h.id_user = :user AND (h.expires_at > :cutoff OR a.expires_at > :cutoff))
                ORDER BY n.id
                """).param("user", userId).param("cutoff", cutoff).query((r, i) -> {
                    boolean publisher = r.getInt("publisher_id") == userId;
                    return new Negotiation(r.getInt("id"), r.getLong("offer_version"),
                            r.getObject("expires_at", OffsetDateTime.class),
                            r.getBoolean("valid") && (publisher || r.getInt("responder_id") == userId),
                            r.getBoolean(publisher ? "p_acceptance" : "r_acceptance"),
                            r.getLong(publisher ? "current_p_token_offer" : "current_r_token_offer"),
                            r.getString(publisher ? "current_p_cards_offer" : "current_r_cards_offer"));
                }).list();
        boolean orphan = jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM trade_token_reservations h
                    LEFT JOIN current_negotiations n ON n.id = h.negotiation_id
                    WHERE h.id_user = :user AND h.expires_at > :cutoff AND n.id IS NULL)
                    OR EXISTS (SELECT 1 FROM trade_card_reservations h
                    LEFT JOIN current_negotiations n ON n.id = h.negotiation_id
                    WHERE h.id_user = :user AND h.expires_at > :cutoff AND n.id IS NULL)
                """).param("user", userId).param("cutoff", cutoff).query(Boolean.class).single();
        if (orphan) throw invalid();
        long tokens = 0;
        var cards = new HashMap<CardArtworkKey, Long>();
        for (var n : negotiations) {
            if (!n.valid() || n.expires() == null || !n.expires().isAfter(cutoff)
                    || n.tokens() < 0 || n.tokens() > Integer.MAX_VALUE) throw invalid();
            var offered = offer(n.cards());
            var tokenHolds = jdbc.sql("""
                    SELECT token_amount, offer_version, expires_at FROM trade_token_reservations
                    WHERE negotiation_id = :negotiation AND id_user = :user
                    """).param("negotiation", n.id()).param("user", userId)
                    .query((r, i) -> new TokenHold(r.getLong("token_amount"), r.getLong("offer_version"),
                            r.getObject("expires_at", OffsetDateTime.class))).list();
            boolean needsTokens = n.accepted() && n.tokens() > 0;
            if (tokenHolds.size() != (needsTokens ? 1 : 0)) throw invalid();
            for (var h : tokenHolds) {
                if (h.amount() != n.tokens() || h.version() != n.version() || !sameTime(h.expires(), n.expires())) throw invalid();
                tokens = add(tokens, h.amount());
            }
            var cardHolds = jdbc.sql("""
                    SELECT id_card, id_card_art, quantity, offer_version, expires_at FROM trade_card_reservations
                    WHERE negotiation_id = :negotiation AND id_user = :user ORDER BY id_card, id_card_art
                    """).param("negotiation", n.id()).param("user", userId)
                    .query((r, i) -> new CardHold(new CardArtworkKey(r.getInt("id_card"), r.getInt("id_card_art")),
                            r.getInt("quantity"), r.getLong("offer_version"), r.getObject("expires_at", OffsetDateTime.class))).list();
            var expected = n.accepted() ? offered : Map.<CardArtworkKey, Integer>of();
            var actual = new HashMap<CardArtworkKey, Integer>();
            for (var h : cardHolds) {
                if (h.quantity() <= 0 || h.version() != n.version() || !sameTime(h.expires(), n.expires())
                        || actual.put(h.key(), h.quantity()) != null) throw invalid();
                cards.merge(h.key(), (long) h.quantity(), ReservationReader::add);
            }
            if (!actual.equals(expected)) throw invalid();
        }
        return new Reservations(tokens, cards);
    }

    private Map<CardArtworkKey, Integer> offer(String value) {
        JsonNode array;
        try { array = json.readTree(value); }
        catch (RuntimeException failure) { throw invalid(); }
        if (array == null || !array.isArray() || array.size() > 30) throw invalid();
        var result = new HashMap<CardArtworkKey, Integer>();
        for (var item : array) {
            if (!item.isObject() || item.size() != 3) throw invalid();
            int card = positiveInt(item.get("cardId"));
            int art = positiveInt(item.get("cardArtId"));
            int quantity = positiveInt(item.get("quantity"));
            if (quantity > 99 || result.put(new CardArtworkKey(card, art), quantity) != null) throw invalid();
        }
        return result;
    }

    private static int positiveInt(JsonNode node) {
        if (node == null || !node.isIntegralNumber() || !node.canConvertToInt() || node.asInt() <= 0) throw invalid();
        return node.asInt();
    }

    private static boolean sameTime(OffsetDateTime a, OffsetDateTime b) { return a != null && a.isEqual(b); }
    private static long add(long a, long b) {
        try { return Math.addExact(a, b); }
        catch (ArithmeticException failure) { throw invalid(); }
    }

    static EconomyFailure invalid() {
        return new EconomyFailure(500, "RESERVATION_STATE_INVALID", "Marketplace reservations are inconsistent.");
    }

    public record Reservations(long scaglie, Map<CardArtworkKey, Long> cards) {
        public Reservations { cards = Map.copyOf(cards); }
        public long copies(CardArtworkKey key) { return cards.getOrDefault(key, 0L); }
    }
    private record Negotiation(int id, long version, OffsetDateTime expires, boolean valid,
                               boolean accepted, long tokens, String cards) { }
    private record TokenHold(long amount, long version, OffsetDateTime expires) { }
    private record CardHold(CardArtworkKey key, int quantity, long version, OffsetDateTime expires) { }
}
