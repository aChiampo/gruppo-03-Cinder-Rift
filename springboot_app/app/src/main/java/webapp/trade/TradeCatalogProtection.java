package webapp.trade;

import java.time.OffsetDateTime;
import java.util.TreeSet;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import webapp.economy.EconomyFailure;
import webapp.locking.TransactionLocks;

/** Called under the exclusive catalog guard, before any card/artwork write. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class TradeCatalogProtection {
    private final JdbcClient jdbc;
    private final TransactionLocks locks;

    public TradeCatalogProtection(JdbcClient jdbc, TransactionLocks locks) {
        this.jdbc = jdbc;
        this.locks = locks;
    }

    public void requireUnused(int cardId) {
        if (referenced(cardId, locks.cutoff())) {
            throw new EconomyFailure(409, "CATALOG_IN_USE_BY_TRADE", "The card or its artwork is referenced by an open trade.");
        }
    }

    private boolean referenced(int cardId, OffsetDateTime cutoff) {
        // JSON containment covers both requested and offered variants, without relying on holds.
        String card = "[{\"cardId\":" + cardId + "}]";
        return jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM original_announces a
                    LEFT JOIN current_negotiations n ON n.announce_id = a.id
                    WHERE a.status IN ('PUBLISHED', 'PENDING') AND a.expires_at > :cutoff
                        AND (a.original_p_cards_offer @> CAST(:card AS jsonb)
                            OR a.original_r_cards_offer @> CAST(:card AS jsonb)
                            OR n.current_p_cards_offer @> CAST(:card AS jsonb)
                            OR n.current_r_cards_offer @> CAST(:card AS jsonb)))
                """).param("cutoff", cutoff).param("card", card).query(Boolean.class).single();
    }

    /** Expired rows no longer reserve copies, but their artwork FK would prevent replacement. */
    public void releaseExpiredArtworkHolds(int cardId) {
        var candidates = jdbc.sql("""
                SELECT DISTINCT n.announce_id, n.id, n.publisher_id, n.responder_id
                FROM trade_card_reservations h
                JOIN current_negotiations n ON n.id = h.negotiation_id
                JOIN original_announces a ON a.id = n.announce_id
                WHERE h.id_card = :card AND h.expires_at <= :cutoff AND a.expires_at <= :cutoff
                """).param("card", cardId).param("cutoff", locks.cutoff())
                .query((r, i) -> new ExpiredReference(r.getInt(1), r.getInt(2), r.getInt(3), r.getInt(4))).list();
        if (candidates.isEmpty()) return;
        var users = new TreeSet<Integer>();
        for (var candidate : candidates) {
            users.add(candidate.publisher());
            users.add(candidate.responder());
        }
        locks.users(users);
        locks.announcements(candidates.stream().map(ExpiredReference::announcement).toList());
        locks.negotiations(candidates.stream().map(ExpiredReference::negotiation).toList());
        locks.inventories(users);
        locks.collections(users);
        locks.holds(users);
        // The exclusive catalog guard excludes concurrent lifecycle and account writers.
        // Delete only expired references to the artworks being replaced; no live hold is released.
        jdbc.sql("""
                DELETE FROM trade_card_reservations h USING current_negotiations n, original_announces a
                WHERE h.negotiation_id = n.id AND n.announce_id = a.id AND h.id_card = :card
                    AND n.id IN (:negotiations) AND h.expires_at <= :cutoff AND a.expires_at <= :cutoff
                """).param("card", cardId).param("negotiations", candidates.stream().map(ExpiredReference::negotiation).toList())
                .param("cutoff", locks.cutoff()).update();
    }

    private record ExpiredReference(int announcement, int negotiation, int publisher, int responder) { }
}
