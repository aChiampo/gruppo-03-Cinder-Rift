package webapp.trade;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import webapp.economy.ReservationValidationService;
import webapp.locking.TransactionLocks;
import static webapp.trade.NegotiationStore.*;
import static webapp.trade.TradeViews.*;

/** F06 acquisition, replacement, consent and rejection, each in one short transaction. */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class NegotiationService {
    private final JdbcClient jdbc;
    private final TransactionLocks locks;
    private final AnnouncementService announcements;
    private final NegotiationStore store;
    private final ReservationValidationService reservations;
    private final TradeSettlementService settlement;

    public NegotiationService(JdbcClient jdbc, TransactionLocks locks, AnnouncementService announcements,
            NegotiationStore store, ReservationValidationService reservations, TradeSettlementService settlement) {
        this.jdbc = jdbc;
        this.locks = locks;
        this.announcements = announcements;
        this.store = store;
        this.reservations = reservations;
        this.settlement = settlement;
    }

    public TradeActionResult start(int actor, int id, JsonNode body) {
        var request = NegotiationRequest.start(body);
        locks.catalogUse();
        var discovered = announcements.state(id);
        var a = discovered.announcement();
        boolean visible = a.publisherId() == actor || Integer.valueOf(actor).equals(discovered.responder())
                || !a.isPrivate() && a.status().equals("PUBLISHED") && a.expiresAt().isAfter(locks.cutoff().toInstant());
        if (!visible) throw new TradeFailure(404, "ANNOUNCEMENT_NOT_FOUND", "The announcement was not found.");
        var users = List.of(a.publisherId(), actor);
        var locked = locks.users(users);
        locks.announcements(List.of(id));
        var current = announcements.state(id);
        a = current.announcement();
        // A response that lost acquisition must not lock a newly discovered responder out of order.
        if (a.isPrivate() || !a.status().equals("PUBLISHED") || a.negotiationId() != null) {
            throw new TradeFailure(409, "ANNOUNCEMENT_UNAVAILABLE", "The announcement is unavailable.");
        }
        if (a.publisherId() == actor) throw new TradeFailure(422, "SELF_TRADE_NOT_ALLOWED", "Choose another publisher's announcement.");
        locks.requireParticipants(locked, List.of(a.publisherId(), actor));
        announcements.requireActive(actor, true);
        announcements.requireActive(a.publisherId(), false);
        locks.inventories(users);
        locks.collections(users);
        locks.holds(users);
        var cutoff = locks.cutoff();
        if (!a.expiresAt().isAfter(cutoff.toInstant())) throw new TradeFailure(410, "ANNOUNCEMENT_EXPIRED", "The announcement has expired.");
        boolean counter = request.mode().equals("COUNTEROFFER");
        if (counter && !a.isNegotiable()) throw notNegotiable();
        var publisher = counter ? request.proposal().publisherOffer() : a.originalPublisherOffer();
        var responder = counter ? request.proposal().responderOffer() : a.originalResponderOffer();
        announcements.validateCatalog(publisher);
        announcements.validateCatalog(responder);
        // Claim exactly one live public row; all subsequent writes roll back if either side fails.
        int acquired = jdbc.sql("""
                UPDATE original_announces SET status = 'PENDING' WHERE id = :id AND status = 'PUBLISHED'
                    AND NOT is_private AND expires_at > :cutoff
                """).param("id", id).param("cutoff", cutoff).update();
        if (acquired != 1) throw new TradeFailure(409, "ANNOUNCEMENT_UNAVAILABLE", "The announcement is unavailable.");
        int negotiation = jdbc.sql("""
                INSERT INTO current_negotiations (announce_id, publisher_id, responder_id, is_private, is_negotiable,
                    current_p_cards_offer, current_p_token_offer, current_r_cards_offer, current_r_token_offer,
                    offer_version, p_acceptance, r_acceptance)
                VALUES (:announcement, :publisher, :responder, false, :negotiable,
                    CAST(:pCards AS jsonb), :pTokens, CAST(:rCards AS jsonb), :rTokens, :version, false, false)
                RETURNING id
                """).param("announcement", id).param("publisher", a.publisherId()).param("responder", actor)
                .param("negotiable", a.isNegotiable()).param("version", counter ? 2L : 1L)
                .params(store.offers(publisher, responder)).query(Integer.class).single();
        if (!counter) {
            acceptSide(store.load(negotiation), a.publisherId(), cutoff);
            if (request.mode().equals("ACCEPT")) {
                acceptSide(store.load(negotiation), actor, cutoff);
                return settlement.settle(actor, negotiation, 1L, cutoff);
            }
        }
        return store.load(negotiation).result();
    }

    public TradeActionResult replace(int actor, int id, JsonNode body) {
        var request = NegotiationRequest.replacement(body);
        var state = lock(actor, id);
        var cutoff = locks.cutoff();
        pending(state, cutoff, false);
        version(state, request.version());
        if (!state.negotiation().isNegotiable()) throw notNegotiable();
        if (request.version() == Long.MAX_VALUE) throw overflow();
        announcements.validateCatalog(request.proposal().publisherOffer());
        announcements.validateCatalog(request.proposal().responderOffer());
        validate(state, cutoff);
        store.release(id);
        jdbc.sql("""
                UPDATE current_negotiations SET current_p_cards_offer = CAST(:pCards AS jsonb),
                    current_p_token_offer = :pTokens, current_r_cards_offer = CAST(:rCards AS jsonb),
                    current_r_token_offer = :rTokens, offer_version = offer_version + 1,
                    p_acceptance = false, r_acceptance = false WHERE id = :id
                """).param("id", id).params(store.offers(request.proposal().publisherOffer(), request.proposal().responderOffer())).update();
        return store.load(id).result();
    }

    public TradeActionResult accept(int actor, int id, JsonNode body) {
        long expected = NegotiationRequest.expectedVersion(body);
        var state = lock(actor, id);
        var cutoff = locks.cutoff();
        pending(state, cutoff, false);
        version(state, expected);
        acceptSide(state, actor, cutoff);
        state = store.load(id);
        if (state.negotiation().publisherAccepted() && state.negotiation().responderAccepted()) {
            return settlement.settle(actor, id, expected, cutoff);
        }
        return state.result();
    }

    public TradeActionResult reject(int actor, int id, JsonNode body) {
        long expected = NegotiationRequest.expectedVersion(body);
        var state = lock(actor, id);
        var cutoff = locks.cutoff();
        pending(state, cutoff, true);
        version(state, expected);
        String status = !state.announcement().expiresAt().isAfter(cutoff.toInstant()) ? "EXPIRED"
                : state.announcement().isPrivate() ? "CANCELLED" : "PUBLISHED";
        return store.close(state, status, null);
    }

    private State lock(int actor, int id) {
        locks.catalogUse();
        var discovered = store.load(id);
        participant(discovered, actor);
        var locked = locks.users(discovered.users());
        locks.announcements(List.of(discovered.announcement().id()));
        locks.negotiations(List.of(id));
        var state = store.load(id);
        locks.requireParticipants(locked, state.users());
        participant(state, actor);
        announcements.requireActive(actor, true);
        for (int user : state.users()) if (user != actor) announcements.requireActive(user, false);
        locks.inventories(state.users());
        locks.collections(state.users());
        locks.holds(state.users());
        return state;
    }

    private void validate(State state, OffsetDateTime cutoff) {
        store.requireHoldOwners(state);
        for (int user : state.users()) reservations.validate(user, cutoff);
    }

    private void acceptSide(State state, int actor, OffsetDateTime cutoff) {
        validate(state, cutoff);
        var n = state.negotiation();
        boolean publisher = actor == n.publisherId();
        if (publisher ? n.publisherAccepted() : n.responderAccepted()) return;
        var offer = publisher ? n.publisherOffer() : n.responderOffer();
        announcements.validateCatalog(n.publisherOffer());
        announcements.validateCatalog(n.responderOffer());
        reservations.requireAvailable(reservations.validate(actor, cutoff), Long.parseLong(offer.scaglie()), AnnouncementService.cards(offer));
        announcements.reserveSide(n.id(), actor, Long.parseLong(n.offerVersion()), offer, cutoff,
                OffsetDateTime.ofInstant(n.expiresAt(), ZoneOffset.UTC));
        String flag = publisher ? "p_acceptance" : "r_acceptance";
        jdbc.sql("UPDATE current_negotiations SET " + flag + " = true WHERE id = :id").param("id", n.id()).update();
        validate(store.load(n.id()), cutoff);
    }

    private static TradeFailure notNegotiable() { return new TradeFailure(409, "NOT_NEGOTIABLE", "The announcement does not allow counteroffers."); }
}
