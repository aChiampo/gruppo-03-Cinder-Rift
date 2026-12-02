package webapp.locking;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transaction-only F06 protocol: catalog, ordered users, decks, announcements,
 * negotiations, inventory, collection, then holds. Lock all participants in one
 * call before locking resources; never extend that set after rereading state.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class TransactionLocks {
    private final JdbcClient jdbc;

    public TransactionLocks(JdbcClient jdbc) { this.jdbc = jdbc; }

    public void catalogUse() { catalog(false); }
    public void catalogChange() { catalog(true); }

    private void catalog(boolean exclusive) {
        if (!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Catalog guards require an active transaction");
        }
        String function = exclusive ? "pg_try_advisory_xact_lock" : "pg_try_advisory_xact_lock_shared";
        if (!jdbc.sql("SELECT " + function + "(1806, 0)").query(Boolean.class).single()) throw new LockUnavailable();
    }

    /** Includes deleted accounts so authorization can be rechecked under the same stable lock. */
    public Set<Integer> users(Collection<Integer> ids) {
        return Set.copyOf(rows("users", "id", ids));
    }

    public List<Integer> decks(Collection<Integer> ids) { return rows("decks", "id", ids); }
    public List<Integer> announcements(Collection<Integer> ids) { return rows("original_announces", "id", ids); }
    public List<Integer> negotiations(Collection<Integer> ids) { return rows("current_negotiations", "id", ids); }
    public List<Integer> inventories(Collection<Integer> users) { return rows("inventory", "id_user", users); }

    public void collections(Collection<Integer> users) {
        if (users.isEmpty()) return;
        attempt(() -> jdbc.sql("""
                SELECT id_user FROM collections WHERE id_user IN (:users)
                ORDER BY id_user, id_card, id_card_art FOR UPDATE NOWAIT
                """).param("users", users).query(Integer.class).list());
    }

    public void holds(Collection<Integer> users) {
        if (users.isEmpty()) return;
        attempt(() -> jdbc.sql("""
                SELECT id_user FROM trade_token_reservations WHERE id_user IN (:users)
                ORDER BY negotiation_id, id_user FOR UPDATE NOWAIT
                """).param("users", users).query(Integer.class).list());
        attempt(() -> jdbc.sql("""
                SELECT id_user FROM trade_card_reservations WHERE id_user IN (:users)
                ORDER BY negotiation_id, id_user, id_card, id_card_art FOR UPDATE NOWAIT
                """).param("users", users).query(Integer.class).list());
    }

    /** Reread participants under resource locks; an incomplete discovery is never repaired out of order. */
    public void requireParticipants(Set<Integer> locked, Collection<Integer> actual) {
        if (!locked.containsAll(actual)) throw new LockUnavailable();
    }

    public OffsetDateTime cutoff() {
        return jdbc.sql("SELECT clock_timestamp()").query(OffsetDateTime.class).single();
    }

    private List<Integer> rows(String table, String key, Collection<Integer> ids) {
        if (ids.isEmpty()) return List.of();
        // Identifiers come exclusively from the fixed methods above, never from requests.
        return attempt(() -> jdbc.sql("SELECT " + key + " FROM " + table + " WHERE " + key
                + " IN (:ids) ORDER BY " + key + " FOR UPDATE NOWAIT")
                .param("ids", ids.stream().distinct().sorted().toList()).query(Integer.class).list());
    }

    /** Also used by repositories whose locked query must return feature-specific columns. */
    public static <T> T attempt(Supplier<T> operation) {
        try { return operation.get(); }
        catch (DataAccessException failure) {
            if (conflict(failure)) throw new LockUnavailable(failure);
            throw failure;
        }
    }

    public static boolean conflict(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && Set.of("55P03", "40P01", "40001").contains(sql.getSQLState())) return true;
        }
        return false;
    }
}
