package webapp.trade;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import webapp.locking.LockUnavailable;
import webapp.locking.TransactionLocks;

/** Account-deletion persistence, used only inside the caller's F01 transaction. */
public final class TradeAccountCleanup {
    private final JdbcClient jdbc;
    private final TransactionLocks locks;

    public TradeAccountCleanup(JdbcClient jdbc) {
        this.jdbc = jdbc;
        this.locks = new TransactionLocks(jdbc);
    }

    /** Discovers every counterpart before taking any user lock, including expired open trades. */
    public Set<Integer> discoverParticipants(int caller, int target) {
        return participants(caller, target, open(target));
    }

    /** Releases both sides explicitly before removing negotiations and then open announcements. */
    public void deleteOpen(int caller, int target, Set<Integer> discovered) {
        var current = open(target);
        requireUnchanged(discovered, participants(caller, target, current));
        locks.announcements(current.stream().map(OpenTrade::announcement).toList());
        locks.negotiations(current.stream().map(OpenTrade::negotiation).filter(java.util.Objects::nonNull).toList());
        current = open(target);
        requireUnchanged(discovered, participants(caller, target, current));
        locks.inventories(discovered);
        locks.collections(discovered);
        locks.holds(discovered);
        var negotiations = current.stream().map(OpenTrade::negotiation).filter(java.util.Objects::nonNull).toList();
        if (!negotiations.isEmpty()) {
            // Do not depend on FK cascades: failures at any step must roll back the common transaction.
            jdbc.sql("DELETE FROM trade_token_reservations WHERE negotiation_id IN (:ids)")
                    .param("ids", negotiations).update();
            jdbc.sql("DELETE FROM trade_card_reservations WHERE negotiation_id IN (:ids)")
                    .param("ids", negotiations).update();
            jdbc.sql("DELETE FROM current_negotiations WHERE id IN (:ids)").param("ids", negotiations).update();
        }
        var announcements = current.stream().map(OpenTrade::announcement).toList();
        if (!announcements.isEmpty()) jdbc.sql("DELETE FROM original_announces WHERE id IN (:ids)")
                .param("ids", announcements).update();
    }

    private List<OpenTrade> open(int target) {
        return jdbc.sql("""
                SELECT a.id, a.publisher_id, n.id AS negotiation_id, n.publisher_id AS negotiation_publisher,
                    n.responder_id FROM original_announces a
                LEFT JOIN current_negotiations n ON n.announce_id = a.id
                WHERE a.status IN ('PUBLISHED', 'PENDING')
                    AND (a.publisher_id = :target OR n.publisher_id = :target OR n.responder_id = :target)
                ORDER BY a.id
                """).param("target", target).query((row, i) -> new OpenTrade(row.getInt("id"), row.getInt("publisher_id"),
                        row.getObject("negotiation_id", Integer.class), row.getObject("negotiation_publisher", Integer.class),
                        row.getObject("responder_id", Integer.class))).list();
    }

    private static Set<Integer> participants(int caller, int target, Collection<OpenTrade> trades) {
        var users = new HashSet<Integer>();
        users.add(caller);
        users.add(target);
        for (var trade : trades) {
            users.add(trade.publisher());
            if (trade.negotiationPublisher() != null) users.add(trade.negotiationPublisher());
            if (trade.responder() != null) users.add(trade.responder());
        }
        return users;
    }

    private static void requireUnchanged(Set<Integer> discovered, Set<Integer> actual) {
        if (!discovered.equals(actual)) throw new LockUnavailable();
    }

    private record OpenTrade(int announcement, int publisher, Integer negotiation,
            Integer negotiationPublisher, Integer responder) { }
}
