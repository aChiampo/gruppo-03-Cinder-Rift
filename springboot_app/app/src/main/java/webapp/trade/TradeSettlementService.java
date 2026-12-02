package webapp.trade;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.Comparator;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import webapp.deck.CardArtworkKey;
import webapp.economy.ReservationValidationService;
import static webapp.trade.NegotiationStore.*;
import static webapp.trade.TradeViews.*;

/** Consumes this trade's holds directly; ordinary spending cannot settle an accepted offer. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class TradeSettlementService {
    private final JdbcClient jdbc;
    private final NegotiationStore store;
    private final AnnouncementService announcements;
    private final ReservationValidationService reservations;

    public TradeSettlementService(JdbcClient jdbc, NegotiationStore store, AnnouncementService announcements,
            ReservationValidationService reservations) {
        this.jdbc = jdbc;
        this.store = store;
        this.announcements = announcements;
        this.reservations = reservations;
    }

    /** Caller holds catalog, ordered participants, announcement, negotiation, resources and holds. */
    TradeActionResult settle(int actor, int id, long expectedVersion, OffsetDateTime cutoff) {
        var state = store.load(id);
        participant(state, actor);
        pending(state, cutoff, false);
        version(state, expectedVersion);
        var n = state.negotiation();
        if (!n.publisherAccepted() || !n.responderAccepted()) throw inconsistent();
        for (int user : state.users()) announcements.requireActive(user, user == actor);
        announcements.validateCatalog(n.publisherOffer());
        announcements.validateCatalog(n.responderOffer());
        store.requireHoldOwners(state);
        // The reader checks exact versioned holds while they still exist, including all other live trades.
        var publisher = reservations.validate(n.publisherId(), cutoff);
        var responder = reservations.validate(n.responderId(), cutoff);
        var pPlan = plan(n.publisherId(), n.publisherOffer(), n.responderOffer(), publisher);
        var rPlan = plan(n.responderId(), n.responderOffer(), n.publisherOffer(), responder);

        // Neither incoming side can finance an outgoing side: both plans have passed before any write.
        // Consume only this negotiation's holds before deleting collection rows whose final ownership is zero.
        store.release(id);
        if (pPlan.user() < rPlan.user()) { apply(pPlan); apply(rPlan); }
        else { apply(rPlan); apply(pPlan); }
        int tradeId = jdbc.sql("""
                INSERT INTO trades_completed (announce_id, is_private, publisher_id, responder_id,
                    final_p_cards_offer, final_p_token_offer, final_r_cards_offer, final_r_token_offer,
                    created_at, completed_at)
                VALUES (:announcement, :private, :publisher, :responder, CAST(:pCards AS jsonb), :pTokens,
                    CAST(:rCards AS jsonb), :rTokens, :created, :completed) RETURNING id
                """).param("announcement", n.announcementId()).param("private", n.isPrivate())
                .param("publisher", n.publisherId()).param("responder", n.responderId())
                .params(store.offers(n.publisherOffer(), n.responderOffer()))
                .param("created", cutoff)
                .param("completed", cutoff).query(Integer.class).single();
        var trade = new CompletedTradeView(tradeId, n.announcementId(), n.publisherId(), n.responderId(),
                n.isPrivate(), cutoff.toInstant(), n.publisherOffer(), n.responderOffer());
        // No ordinary reservation read is permitted between consumption and removing the accepted negotiation.
        return store.close(state, "COMPLETED", trade);
    }

    private Plan plan(int user, Offer outgoing, Offer incoming, ReservationValidationService.Availability available) {
        long ownTokens = Long.parseLong(outgoing.scaglie());
        long totalTokens = available.reservations().scaglie();
        long otherTokens = totalTokens - ownTokens;
        long balance = available.scaglie() + totalTokens;
        long afterOutgoing = balance - ownTokens;
        if (otherTokens < 0 || afterOutgoing < otherTokens) throw inconsistent();
        int finalBalance = resource(afterOutgoing + Long.parseLong(incoming.scaglie()));
        var before = new HashMap<CardArtworkKey, Counts>();
        jdbc.sql("SELECT id_card, id_card_art, owned_replica, tradable_replica FROM collections WHERE id_user = :user")
                .param("user", user).query((r, i) -> {
                    before.put(new CardArtworkKey(r.getInt("id_card"), r.getInt("id_card_art")),
                            new Counts(r.getInt("owned_replica"), r.getInt("tradable_replica")));
                    return 0;
                }).list();
        var out = AnnouncementService.cards(outgoing);
        var in = AnnouncementService.cards(incoming);
        var keys = new TreeSet<CardArtworkKey>(Comparator.comparingInt(CardArtworkKey::cardId).thenComparingInt(CardArtworkKey::cardArtId));
        keys.addAll(out.keySet());
        keys.addAll(in.keySet());
        var after = new java.util.LinkedHashMap<CardArtworkKey, Counts>();
        for (var key : keys) {
            var counts = before.getOrDefault(key, new Counts(0, 0));
            long quantity = out.getOrDefault(key, 0);
            long otherCopies = available.reservations().copies(key) - quantity;
            long ownedAfterOutgoing = (long) counts.owned() - quantity;
            long tradableAfterOutgoing = (long) counts.tradable() - quantity;
            if (otherCopies < 0 || ownedAfterOutgoing < otherCopies || tradableAfterOutgoing < otherCopies) throw inconsistent();
            int ownedAfter = resource(ownedAfterOutgoing + in.getOrDefault(key, 0));
            int tradableAfter = resource(tradableAfterOutgoing);
            if (tradableAfter > ownedAfter) throw inconsistent();
            after.put(key, new Counts(ownedAfter, tradableAfter));
        }
        return new Plan(user, finalBalance, after);
    }

    private void apply(Plan plan) {
        if (jdbc.sql("UPDATE inventory SET cobalt_shards = :balance WHERE id_user = :user")
                .param("balance", plan.balance()).param("user", plan.user()).update() != 1) throw overflow();
        for (var entry : plan.cards().entrySet()) {
            var key = entry.getKey();
            var counts = entry.getValue();
            if (counts.owned() == 0) {
                jdbc.sql("DELETE FROM collections WHERE id_user = :user AND id_card = :card AND id_card_art = :art")
                        .param("user", plan.user()).param("card", key.cardId()).param("art", key.cardArtId()).update();
            } else {
                jdbc.sql("""
                        INSERT INTO collections (id_user, id_card, id_card_art, owned_replica, tradable_replica)
                        VALUES (:user, :card, :art, :owned, :tradable)
                        ON CONFLICT (id_user, id_card, id_card_art) DO UPDATE
                        SET owned_replica = EXCLUDED.owned_replica, tradable_replica = EXCLUDED.tradable_replica
                        """).param("user", plan.user()).param("card", key.cardId()).param("art", key.cardArtId())
                        .param("owned", counts.owned()).param("tradable", counts.tradable()).update();
            }
        }
    }

    private static int resource(long value) {
        if (value < 0 || value > Integer.MAX_VALUE) throw overflow();
        return (int) value;
    }

    private record Counts(int owned, int tradable) { }
    private record Plan(int user, int balance, Map<CardArtworkKey, Counts> cards) { }
}
