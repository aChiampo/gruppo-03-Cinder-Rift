package webapp.trade;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import static webapp.trade.TradeViews.*;

/** Persistence shared by negotiation and settlement, inside the caller's locked transaction. */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class NegotiationStore {
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final AnnouncementService announcements;

    public NegotiationStore(JdbcClient jdbc, JsonMapper json, AnnouncementService announcements) {
        this.jdbc = jdbc;
        this.json = json;
        this.announcements = announcements;
    }

    State load(int id) {
        var n = jdbc.sql("""
                SELECT n.*, a.expires_at, a.status FROM current_negotiations n
                JOIN original_announces a ON a.id = n.announce_id WHERE n.id = :id
                """).param("id", id).query((r, i) -> new NegotiationView(r.getInt("id"), r.getInt("announce_id"),
                        r.getInt("publisher_id"), r.getInt("responder_id"), r.getBoolean("is_private"), r.getBoolean("is_negotiable"),
                        r.getObject("expires_at", OffsetDateTime.class).toInstant(), r.getString("status"),
                        Long.toString(r.getLong("offer_version")),
                        new Offer(List.of(json.readValue(r.getString("current_p_cards_offer"), CardOffer[].class)), Long.toString(r.getLong("current_p_token_offer"))),
                        new Offer(List.of(json.readValue(r.getString("current_r_cards_offer"), CardOffer[].class)), Long.toString(r.getLong("current_r_token_offer"))),
                        r.getBoolean("p_acceptance"), r.getBoolean("r_acceptance")))
                .optional().orElseThrow(NegotiationStore::missing);
        var a = announcements.state(n.announcementId()).announcement();
        if (a.publisherId() != n.publisherId() || a.isPrivate() != n.isPrivate()
                || a.isNegotiable() != n.isNegotiable() || n.publisherId() == n.responderId()
                || Long.parseLong(n.offerVersion()) <= 0) throw inconsistent();
        return new State(a, n);
    }

    Map<String, Object> offers(Offer publisher, Offer responder) {
        return Map.of("pCards", json.writeValueAsString(publisher.cards()), "pTokens", Long.parseLong(publisher.scaglie()),
                "rCards", json.writeValueAsString(responder.cards()), "rTokens", Long.parseLong(responder.scaglie()));
    }

    void release(int id) {
        jdbc.sql("DELETE FROM trade_token_reservations WHERE negotiation_id = :id").param("id", id).update();
        jdbc.sql("DELETE FROM trade_card_reservations WHERE negotiation_id = :id").param("id", id).update();
    }

    TradeActionResult close(State state, String status, CompletedTradeView trade) {
        int id = state.negotiation().id();
        release(id);
        jdbc.sql("DELETE FROM current_negotiations WHERE id = :id").param("id", id).update();
        var a = state.announcement();
        jdbc.sql("UPDATE original_announces SET status = :status WHERE id = :id")
                .param("status", status).param("id", a.id()).update();
        return new TradeActionResult(new AnnouncementView(a.id(), a.publisherId(), a.createdAt(), a.expiresAt(),
                status, a.isPrivate(), a.isNegotiable(), a.originalPublisherOffer(), a.originalResponderOffer(), null), null, trade);
    }

    void requireHoldOwners(State state) {
        var n = state.negotiation();
        if (jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM trade_token_reservations WHERE negotiation_id = :id
                    AND id_user NOT IN (:publisher, :responder))
                OR EXISTS (SELECT 1 FROM trade_card_reservations WHERE negotiation_id = :id
                    AND id_user NOT IN (:publisher, :responder))
                """).param("id", n.id()).param("publisher", n.publisherId()).param("responder", n.responderId())
                .query(Boolean.class).single()) throw inconsistent();
    }

    static void participant(State state, int actor) {
        var n = state.negotiation();
        if (actor != n.publisherId() && actor != n.responderId()) throw missing();
    }

    static void pending(State state, OffsetDateTime cutoff, boolean allowExpired) {
        if (!state.announcement().status().equals("PENDING")) {
            throw new TradeFailure(409, "ANNOUNCEMENT_UNAVAILABLE", "The announcement is unavailable.");
        }
        if (!allowExpired && !state.announcement().expiresAt().isAfter(cutoff.toInstant())) {
            throw new TradeFailure(410, "ANNOUNCEMENT_EXPIRED", "The announcement has expired.");
        }
    }

    static void version(State state, long expected) {
        if (Long.parseLong(state.negotiation().offerVersion()) != expected) {
            throw new TradeFailure(409, "VERSION_CONFLICT", "The offer has changed. Refresh the negotiation before continuing.");
        }
    }

    static TradeFailure missing() { return new TradeFailure(404, "NEGOTIATION_NOT_FOUND", "The negotiation was not found."); }
    static TradeFailure inconsistent() { return new TradeFailure(500, "RESERVATION_STATE_INVALID", "Marketplace reservations are inconsistent."); }
    static TradeFailure overflow() { return new TradeFailure(500, "INTERNAL_ERROR", "The trade exceeds the supported resource domain."); }

    record State(AnnouncementView announcement, NegotiationView negotiation) {
        List<Integer> users() { return List.of(negotiation.publisherId(), negotiation.responderId()); }
        TradeActionResult result() { return new TradeActionResult(announcement, negotiation, null); }
    }
}
