package webapp.trade;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import webapp.deck.CardArtworkKey;
import webapp.economy.ReservationValidationService;
import webapp.locking.TransactionLocks;
import static webapp.trade.TradeViews.*;

/** Short F06 write transactions; the stable user locks also serialize absent resources. */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class AnnouncementService {
    private final JdbcClient jdbc;
    private final TransactionLocks locks;
    private final ReservationValidationService reservations;
    private final JsonMapper json;

    public AnnouncementService(JdbcClient jdbc, TransactionLocks locks,
            ReservationValidationService reservations, JsonMapper json) {
        this.jdbc = jdbc;
        this.locks = locks;
        this.reservations = reservations;
        this.json = json;
    }

    public TradeActionResult create(int publisher, tools.jackson.databind.JsonNode body) {
        var request = CreateAnnouncementRequest.parse(body);
        if (request.recipientId() != null && request.recipientId() == publisher) {
            throw new TradeFailure(422, "SELF_TRADE_NOT_ALLOWED", "Choose another recipient.");
        }
        locks.catalogUse();
        var users = request.isPrivate() ? List.of(publisher, request.recipientId()) : List.of(publisher);
        locks.users(users);
        requireActive(publisher, true);
        if (request.isPrivate()) {
            requireActive(request.recipientId(), false);
            if (!jdbc.sql("""
                    SELECT EXISTS (SELECT 1 FROM friendships
                        WHERE user_a_id = :a AND user_b_id = :b AND status = 'accepted')
                    """).param("a", Math.min(publisher, request.recipientId()))
                    .param("b", Math.max(publisher, request.recipientId())).query(Boolean.class).single()) {
                throw new TradeFailure(409, "FRIENDSHIP_REQUIRED", "An accepted friendship is required.");
            }
            locks.inventories(users);
            locks.collections(users);
            locks.holds(users);
        }
        var now = locks.cutoff();
        long count = jdbc.sql("""
                SELECT count(*) FROM original_announces WHERE publisher_id = :user
                    AND status IN ('PUBLISHED', 'PENDING') AND expires_at > :cutoff
                """).param("user", publisher).param("cutoff", now).query(Long.class).single();
        if (count >= 20) throw new TradeFailure(409, "ANNOUNCEMENT_LIMIT_REACHED", "The open announcement limit has been reached.");
        validateCatalog(request.publisherOffer());
        validateCatalog(request.responderOffer());
        if (request.isPrivate()) {
            reservations.requireAvailable(reservations.validate(publisher, now),
                    Long.parseLong(request.publisherOffer().scaglie()), cards(request.publisherOffer()));
        }
        // An explicit 48-hour duration is independent of the database session's timezone/DST.
        var expires = now.plusDays(2);
        int id = jdbc.sql("""
                INSERT INTO original_announces (publisher_id, created_at, expires_at, status,
                    is_private, is_negotiable, original_p_cards_offer, original_p_token_offer,
                    original_r_cards_offer, original_r_token_offer)
                VALUES (:publisher, :created, :expires, :status, :private, :negotiable,
                    CAST(:pCards AS jsonb), :pTokens, CAST(:rCards AS jsonb), :rTokens) RETURNING id
                """).param("publisher", publisher).param("created", now).param("expires", expires)
                .param("status", request.isPrivate() ? "PENDING" : "PUBLISHED")
                .param("private", request.isPrivate()).param("negotiable", request.isNegotiable())
                .params(offers(request)).query(Integer.class).single();
        NegotiationView negotiation = null;
        if (request.isPrivate()) {
            int negotiationId = jdbc.sql("""
                    INSERT INTO current_negotiations (announce_id, publisher_id, responder_id,
                        is_private, is_negotiable, current_p_cards_offer, current_p_token_offer,
                        current_r_cards_offer, current_r_token_offer, offer_version, p_acceptance, r_acceptance)
                    VALUES (:announcement, :publisher, :responder, true, :negotiable,
                        CAST(:pCards AS jsonb), :pTokens, CAST(:rCards AS jsonb), :rTokens, 1, false, false)
                    RETURNING id
                    """).param("announcement", id).param("publisher", publisher).param("responder", request.recipientId())
                    .param("negotiable", request.isNegotiable()).params(offers(request)).query(Integer.class).single();
            reserveSide(negotiationId, publisher, 1, request.publisherOffer(), now, expires);
            jdbc.sql("UPDATE current_negotiations SET p_acceptance = true WHERE id = :id").param("id", negotiationId).update();
            // Check the committed invariant only after both the holds and acceptance exist.
            reservations.validate(publisher, now);
            negotiation = new NegotiationView(negotiationId, id, publisher, request.recipientId(), true,
                    request.isNegotiable(), expires.toInstant(), "PENDING", "1", request.publisherOffer(),
                    request.responderOffer(), true, false);
        }
        return new TradeActionResult(new AnnouncementView(id, publisher, now.toInstant(), expires.toInstant(),
                request.isPrivate() ? "PENDING" : "PUBLISHED", request.isPrivate(), request.isNegotiable(),
                request.publisherOffer(), request.responderOffer(), negotiation == null ? null : negotiation.id()), negotiation, null);
    }

    public TradeActionResult cancel(int publisher, int id) {
        locks.catalogUse();
        var discovered = state(id);
        requirePublisher(discovered, publisher, locks.cutoff());
        var users = new ArrayList<Integer>();
        users.add(publisher);
        users.add(discovered.announcement().publisherId());
        if (discovered.responder() != null) users.add(discovered.responder());
        var locked = locks.users(users);
        locks.announcements(List.of(id));
        var current = state(id);
        if (current.announcement().negotiationId() != null) locks.negotiations(List.of(current.announcement().negotiationId()));
        current = state(id);
        var actual = new ArrayList<Integer>();
        actual.add(current.announcement().publisherId());
        if (current.responder() != null) actual.add(current.responder());
        locks.requireParticipants(locked, actual);
        requireActive(publisher, true);
        locks.inventories(actual);
        locks.collections(actual);
        locks.holds(actual);
        var cutoff = locks.cutoff();
        var announcement = current.announcement();
        requirePublisher(current, publisher, cutoff);
        if (!List.of("PUBLISHED", "PENDING").contains(announcement.status())) {
            throw new TradeFailure(409, "ANNOUNCEMENT_UNAVAILABLE", "The announcement is already closed.");
        }
        Integer negotiationId = announcement.negotiationId();
        if (negotiationId != null) {
            jdbc.sql("DELETE FROM trade_token_reservations WHERE negotiation_id = :id").param("id", negotiationId).update();
            jdbc.sql("DELETE FROM trade_card_reservations WHERE negotiation_id = :id").param("id", negotiationId).update();
            jdbc.sql("DELETE FROM current_negotiations WHERE id = :id").param("id", negotiationId).update();
        }
        String status = announcement.expiresAt().isAfter(cutoff.toInstant()) ? "CANCELLED" : "EXPIRED";
        jdbc.sql("UPDATE original_announces SET status = :status WHERE id = :id")
                .param("status", status).param("id", id).update();
        return new TradeActionResult(new AnnouncementView(id, publisher, announcement.createdAt(), announcement.expiresAt(),
                status, announcement.isPrivate(), announcement.isNegotiable(), announcement.originalPublisherOffer(),
                announcement.originalResponderOffer(), null), null, null);
    }

    void validateCatalog(Offer offer) {
        for (var card : offer.cards()) {
            if (!jdbc.sql("""
                    SELECT EXISTS (SELECT 1 FROM cards c JOIN cards_arts ca ON ca.id_card = c.id
                        WHERE c.id = :card AND ca.id_art = :art AND NOT c.is_deleted)
                    """).param("card", card.cardId()).param("art", card.cardArtId()).query(Boolean.class).single()) {
                throw CreateAnnouncementRequest.validation();
            }
        }
    }

    void reserveSide(int negotiation, int publisher, long version, Offer offer, OffsetDateTime now, OffsetDateTime expires) {
        long amount = Long.parseLong(offer.scaglie());
        if (amount > 0) jdbc.sql("""
                INSERT INTO trade_token_reservations (negotiation_id, id_user, offer_version, token_amount, created_at, expires_at)
                VALUES (:negotiation, :user, :version, :amount, :created, :expires)
                """).param("negotiation", negotiation).param("user", publisher).param("amount", amount)
                .param("version", version).param("created", now).param("expires", expires).update();
        for (var card : offer.cards()) jdbc.sql("""
                INSERT INTO trade_card_reservations (negotiation_id, id_user, id_card, id_card_art,
                    offer_version, quantity, created_at, expires_at)
                VALUES (:negotiation, :user, :card, :art, :version, :quantity, :created, :expires)
                """).param("negotiation", negotiation).param("user", publisher).param("card", card.cardId())
                .param("art", card.cardArtId()).param("quantity", card.quantity()).param("version", version)
                .param("created", now).param("expires", expires).update();
    }

    private Map<String, Object> offers(CreateAnnouncementRequest request) {
        return Map.of("pCards", json.writeValueAsString(request.publisherOffer().cards()),
                "pTokens", Long.parseLong(request.publisherOffer().scaglie()),
                "rCards", json.writeValueAsString(request.responderOffer().cards()),
                "rTokens", Long.parseLong(request.responderOffer().scaglie()));
    }

    static Map<CardArtworkKey, Integer> cards(Offer offer) {
        var result = new LinkedHashMap<CardArtworkKey, Integer>();
        for (var card : offer.cards()) result.put(new CardArtworkKey(card.cardId(), card.cardArtId()), card.quantity());
        return result;
    }

    void requireActive(int user, boolean principal) {
        if (!jdbc.sql("SELECT EXISTS (SELECT 1 FROM users WHERE id = :id AND NOT is_deleted)")
                .param("id", user).query(Boolean.class).single()) {
            throw new TradeFailure(principal ? 401 : 404, principal ? "UNAUTHORIZED" : "USER_NOT_FOUND", "The account is unavailable.");
        }
    }

    private static void requirePublisher(State state, int publisher, OffsetDateTime cutoff) {
        var announcement = state.announcement();
        if (announcement.publisherId() == publisher) return;
        boolean visible = (announcement.status().equals("PENDING") && Integer.valueOf(publisher).equals(state.responder())
                || announcement.status().equals("PUBLISHED") && !announcement.isPrivate())
                && announcement.expiresAt().isAfter(cutoff.toInstant());
        if (!visible) throw missing();
        throw new TradeFailure(403, "FORBIDDEN", "Only the publisher can cancel the announcement.");
    }

    State state(int id) {
        return jdbc.sql("""
                SELECT a.*, n.id AS negotiation_id, n.responder_id FROM original_announces a
                LEFT JOIN current_negotiations n ON n.announce_id = a.id WHERE a.id = :id
                """).param("id", id).query((r, i) -> new State(new AnnouncementView(r.getInt("id"), r.getInt("publisher_id"),
                        r.getObject("created_at", OffsetDateTime.class).toInstant(), r.getObject("expires_at", OffsetDateTime.class).toInstant(),
                        r.getString("status"), r.getBoolean("is_private"), r.getBoolean("is_negotiable"),
                        new Offer(List.of(json.readValue(r.getString("original_p_cards_offer"), CardOffer[].class)), Long.toString(r.getLong("original_p_token_offer"))),
                        new Offer(List.of(json.readValue(r.getString("original_r_cards_offer"), CardOffer[].class)), Long.toString(r.getLong("original_r_token_offer"))),
                        r.getObject("negotiation_id", Integer.class)), r.getObject("responder_id", Integer.class)))
                .optional().orElseThrow(AnnouncementService::missing);
    }

    private static TradeFailure missing() { return new TradeFailure(404, "ANNOUNCEMENT_NOT_FOUND", "The announcement was not found."); }
    record State(AnnouncementView announcement, Integer responder) { }
}
