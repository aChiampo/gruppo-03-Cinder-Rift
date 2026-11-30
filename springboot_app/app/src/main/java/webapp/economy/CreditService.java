package webapp.economy;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Adds Scaglie without changing any reservations or other inventory resources. */
@Service
public class CreditService {
    private final JdbcClient jdbc;

    public CreditService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Credits Scaglie as part of the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public CreditResult creditScaglie(int userId, long amount) {
        if (userId <= 0) throw new IllegalArgumentException("User ID must be positive");
        if (amount <= 0) throw new IllegalArgumentException("A credit must be positive");

        var active = jdbc.sql("SELECT id FROM users WHERE id = :user AND NOT is_deleted FOR UPDATE NOWAIT")
                .param("user", userId).query(Integer.class).optional();
        if (active.isEmpty()) {
            throw new EconomyFailure(403, "FORBIDDEN", "The account cannot receive resources.");
        }

        var balance = jdbc.sql("SELECT id, cobalt_shards FROM inventory WHERE id_user = :user FOR UPDATE NOWAIT")
                .param("user", userId).query((row, rowNumber) ->
                        new Balance(row.getInt("id"), row.getInt("cobalt_shards")))
                .optional()
                .orElseThrow(() -> new EconomyFailure(
                        500, "INTERNAL_ERROR", "The user's inventory is unavailable."));
        if (balance.cobaltShards() < 0) {
            throw new EconomyFailure(500, "INVENTORY_STATE_INVALID", "The Scaglie balance is invalid.");
        }

        int creditedBalance = Math.toIntExact(Math.addExact((long) balance.cobaltShards(), amount));
        int changed = jdbc.sql("UPDATE inventory SET cobalt_shards = :balance WHERE id = :inventory")
                .param("balance", creditedBalance).param("inventory", balance.id()).update();
        if (changed != 1) throw new IllegalStateException("Locked inventory disappeared");
        return new CreditResult(balance.id(), creditedBalance);
    }

    public record CreditResult(int inventoryId, int cobaltShards) { }

    private record Balance(int id, int cobaltShards) { }
}
