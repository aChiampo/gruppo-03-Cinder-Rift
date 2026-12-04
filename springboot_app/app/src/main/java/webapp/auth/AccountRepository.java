package webapp.auth;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import webapp.locking.TransactionLocks;
import webapp.trade.TradeAccountCleanup;

/** Uses v1.1 database defaults and constraints for account, inventory, and session persistence. */
@Repository
class AccountRepository {
    private static final String PROFILE_COLUMNS = "u.id, u.nickname, u.email, r.code AS role, u.ranking_points, u.url_user_icon";
    // Share the role allowlist across password login, refresh rotation, and bearer authentication.
    private static final String ACTIVE_ACCOUNTS = """
            FROM users u JOIN roles r ON r.id = u.id_role
            WHERE NOT u.is_deleted AND r.code IN ('USER', 'ADMIN')
            """;
    private static final String SELECT_PROFILE = "SELECT " + PROFILE_COLUMNS + " " + ACTIVE_ACCOUNTS;

    private final JdbcClient jdbc;

    AccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Locks an active account before password verification or reset-token issuance.
     *
     * @param email normalized email address
     * @return the account and its password hash, or empty if the account cannot sign in
     */
    Optional<Account> lockByEmail(String email) {
        return jdbc.sql("SELECT " + PROFILE_COLUMNS + ", u.hash_password " + ACTIVE_ACCOUNTS
                + " AND u.email = :email FOR UPDATE OF u")
                .param("email", email)
                .query(AccountRepository::mapAccount)
                .optional();
    }

    /**
     * Takes the common user lock for refresh and password-reset transactions.
     *
     * @param userId the user that owns the refresh token
     * @return the current profile, or empty if the account is inactive or missing
     */
    Optional<UserProfile> lockActiveProfile(int userId) {
        return jdbc.sql(SELECT_PROFILE + " AND u.id = :userId FOR UPDATE OF u")
                .param("userId", userId)
                .query((row, rowNumber) -> mapProfile(row))
                .optional();
    }

    /** Locks caller, target and all open-trade counterparts once, in a stable order. */
    List<AccountState> lockAccountsForDeletion(int callerId, int targetId) {
        var locks = new TransactionLocks(jdbc);
        locks.catalogUse();
        var participants = discoverDeletionParticipants(callerId, targetId);
        locks.users(participants);
        return jdbc.sql("""
                SELECT u.id, r.code AS role, u.is_deleted
                FROM users u JOIN roles r ON r.id = u.id_role
                WHERE u.id IN (:participants)
                ORDER BY u.id
                """)
                .param("participants", participants)
                .query((row, rowNumber) -> new AccountState(
                        row.getInt("id"), row.getString("role"), row.getBoolean("is_deleted")))
                .list();
    }

    /** Optimistic discovery is deliberately separate from locking and must be rechecked. */
    Set<Integer> discoverDeletionParticipants(int callerId, int targetId) {
        return new TradeAccountCleanup(jdbc).discoverParticipants(callerId, targetId);
    }

    /** Runs after authorization, retaining the exact discovered set for the post-lock recheck. */
    void deleteOpenTrades(int callerId, int targetId, List<AccountState> locked) {
        new TradeAccountCleanup(jdbc).deleteOpen(callerId, targetId,
                locked.stream().map(AccountState::id).collect(Collectors.toSet()));
    }

    /** Preserves the account and its foreign-key references while disabling authentication. */
    void markDeleted(int userId) {
        int updated = jdbc.sql("UPDATE users SET is_deleted = true WHERE id = :userId")
                .param("userId", userId).update();
        if (updated != 1) {
            throw new IllegalStateException("The locked account is missing");
        }
    }

    /** Called under the target user lock, in the same transaction as soft deletion. */
    void deleteFriendships(int userId) {
        jdbc.sql("DELETE FROM friendships WHERE user_a_id = :id OR user_b_id = :id")
                .param("id", userId).update();
    }

    /** Removes reward ledger entries because account deletion is a soft delete. */
    void deleteBattleRewards(int userId) {
        jdbc.sql("DELETE FROM battle_rewards WHERE user_id = :userId")
                .param("userId", userId).update();
    }

    /** Removes every recovery secret for an account being deleted. */
    void deletePasswordResetTokens(int userId) {
        jdbc.sql("DELETE FROM password_reset_tokens WHERE id_user = :userId")
                .param("userId", userId).update();
    }

    /**
     * Checks that the session belongs to an active account and can still authenticate requests.
     *
     * @param userId account ID from the validated JWT subject
     * @param sessionId refresh-token row ID from the validated JWT
     * @param now exclusive expiration cutoff
     * @return the current profile and role, or empty if the account or session is unusable
     */
    Optional<UserProfile> findActiveSessionProfile(int userId, int sessionId, Instant now) {
        return jdbc.sql(SELECT_PROFILE + """
                 AND u.id = :userId AND EXISTS (
                    SELECT 1 FROM refresh_tokens t
                    WHERE t.id = :sessionId AND t.id_user = u.id
                      AND t.revoked_at IS NULL AND t.expires_at > :now
                 )
                """)
                .param("userId", userId)
                .param("sessionId", sessionId)
                .param("now", utc(now))
                .query((row, rowNumber) -> mapProfile(row))
                .optional();
    }

    /**
     * Inserts a player with the role designated by {@code ROLES.code = 'USER'}.
     *
     * @param nickname trimmed display name
     * @param email normalized email address
     * @param passwordHash encoded password for persistence
     * @return the new profile, or empty if the insert conflicts with an existing row
     * @throws IllegalStateException if the database has no {@code USER} role
     */
    Optional<UserProfile> insertPlayer(String nickname, String email, String passwordHash) {
        int roleId = jdbc.sql("SELECT id FROM roles WHERE code = 'USER'")
                .query(Integer.class)
                .optional()
                .orElseThrow(() -> new IllegalStateException("The USER role is missing"));

        // Let the unique constraints arbitrate concurrent registrations in the insert itself.
        return jdbc.sql("""
                INSERT INTO users (nickname, email, hash_password, id_role)
                VALUES (:nickname, :email, :passwordHash, :roleId)
                ON CONFLICT DO NOTHING
                RETURNING id, nickname, email, 'USER' AS role, ranking_points, url_user_icon
                """)
                .param("nickname", nickname)
                .param("email", email)
                .param("passwordHash", passwordHash)
                .param("roleId", roleId)
                .query((row, rowNumber) -> mapProfile(row))
                .optional();
    }

    /**
     * Grants the starting balance and Standard cards in the registration transaction.
     *
     * @param userId the account being created in the same transaction
     */
    void createInventory(int userId) {
        new TransactionLocks(jdbc).catalogUse();
        jdbc.sql("INSERT INTO inventory (id_user, cobalt_shards) VALUES (:userId, 500)")
                .param("userId", userId)
                .update();

        var equipment = starterCards("t.code = 'EQUIPMENT' AND e.code = 'CR01'");
        var creatures = new ArrayList<>(starterCards("t.code = 'CREATURE' AND r.code = 'COMMON' AND c.energy_cost = 1"));
        if (equipment.size() != 5 || creatures.size() < 15) {
            throw new IllegalStateException("The starting card pools are incomplete");
        }

        Collections.shuffle(creatures);
        var cards = new ArrayList<>(equipment);
        cards.addAll(creatures.subList(0, 15));
        cards.forEach(card -> jdbc.sql("""
                INSERT INTO collections (id_user, id_card, id_card_art, owned_replica, tradable_replica)
                VALUES (:userId, :cardId, :artId, 1, 0)
                """)
                .param("userId", userId).param("cardId", card.id()).param("artId", card.artId())
                .update());
    }

    private List<StarterCard> starterCards(String criteria) {
        return jdbc.sql("""
                SELECT c.id, a.id_art FROM cards c
                JOIN card_types t ON t.id = c.id_type AND NOT t.is_deleted
                JOIN rarities r ON r.id = c.id_rarity AND NOT r.is_deleted
                JOIN expansions e ON e.id = c.id_expansion AND NOT e.is_deleted
                JOIN factions f ON f.id = c.id_faction AND NOT f.is_deleted
                JOIN cards_arts a ON a.id_card = c.id AND a.art_code = 'STANDARD'
                WHERE NOT c.is_deleted AND
                """ + criteria + " ORDER BY c.id")
                .query((row, rowNumber) -> new StarterCard(row.getInt("id"), row.getInt("id_art")))
                .list();
    }

    private record StarterCard(int id, int artId) {}

    /**
     * Stores the digest of a newly issued refresh token and returns the session reference for the JWT.
     *
     * @param userId the owning account
     * @param tokenHash the SHA-256 digest of the refresh token in hexadecimal
     * @param now the issuance time
     * @param expiresAt the exclusive expiration time
     * @return the generated refresh-token row ID
     */
    int insertRefreshToken(int userId, String tokenHash, Instant now, Instant expiresAt) {
        return jdbc.sql("""
                INSERT INTO refresh_tokens (id_user, token_hash, created_at, expires_at)
                VALUES (:userId, :tokenHash, :now, :expiresAt)
                RETURNING id
                """)
                .param("userId", userId)
                .param("tokenHash", tokenHash)
                .param("now", utc(now))
                .param("expiresAt", utc(expiresAt))
                .query(Integer.class)
                .single();
    }

    /**
     * Locates the account to lock before checking whether the token can be consumed.
     *
     * @param tokenHash the SHA-256 digest of the presented token in hexadecimal
     * @return the owner ID if the digest is known, regardless of expiration or revocation
     */
    Optional<Integer> findRefreshTokenOwner(String tokenHash) {
        return jdbc.sql("SELECT id_user FROM refresh_tokens WHERE token_hash = :tokenHash")
                .param("tokenHash", tokenHash)
                .query(Integer.class)
                .optional();
    }

    /**
     * Marks an unexpired, unrevoked token as revoked in a single conditional update.
     * Only one concurrent update of the same token can succeed.
     *
     * @param tokenHash the SHA-256 digest of the presented token in hexadecimal
     * @param now the revocation time and exclusive expiration cutoff
     * @return whether the update revoked a usable token
     */
    boolean revokeRefreshToken(String tokenHash, Instant now) {
        return jdbc.sql("""
                UPDATE refresh_tokens SET revoked_at = :now
                WHERE token_hash = :tokenHash AND revoked_at IS NULL AND expires_at > :now
                """)
                .param("tokenHash", tokenHash)
                .param("now", utc(now))
                .update() == 1;
    }

    /**
     * Deletes unusable sessions without retaining expired or revoked token records.
     *
     * @param now inclusive expiration cutoff, shared by the entire cleanup run
     * @return the number of deleted sessions
     */
    int deleteExpiredOrRevokedRefreshTokens(Instant now) {
        return jdbc.sql("""
                DELETE FROM refresh_tokens
                WHERE expires_at <= :now OR revoked_at IS NOT NULL
                """)
                .param("now", utc(now))
                .update();
    }

    /** Stores only the digest; issuing another token preserves all earlier tokens. */
    void insertPasswordResetToken(int userId, String tokenHash, Instant now, Instant expiresAt) {
        jdbc.sql("""
                INSERT INTO password_reset_tokens (id_user, token_hash, created_at, expires_at)
                VALUES (:userId, :tokenHash, :now, :expiresAt)
                """)
                .param("userId", userId).param("tokenHash", tokenHash)
                .param("now", utc(now)).param("expiresAt", utc(expiresAt)).update();
    }

    /** Finds the stable user row to lock before consuming the token. */
    Optional<Integer> findPasswordResetTokenOwner(String tokenHash) {
        return jdbc.sql("SELECT id_user FROM password_reset_tokens WHERE token_hash = :tokenHash")
                .param("tokenHash", tokenHash).query(Integer.class).optional();
    }

    /** Consumes a token only once, including when concurrent requests present the same secret. */
    boolean consumePasswordResetToken(int userId, String tokenHash, Instant now) {
        return jdbc.sql("""
                UPDATE password_reset_tokens SET used_at = :now
                WHERE id_user = :userId AND token_hash = :tokenHash
                  AND used_at IS NULL AND expires_at > :now
                """)
                .param("userId", userId).param("tokenHash", tokenHash).param("now", utc(now)).update() == 1;
    }

    /** Updates the password while the caller holds the user's lock. */
    void updatePassword(int userId, String passwordHash) {
        int updated = jdbc.sql("UPDATE users SET hash_password = :passwordHash WHERE id = :userId")
                .param("userId", userId).param("passwordHash", passwordHash).update();
        if (updated != 1) {
            throw new IllegalStateException("The locked account is missing");
        }
    }

    /** Other outstanding recovery links stop working only after a successful password reset. */
    void deleteOtherPasswordResetTokens(int userId, String consumedHash) {
        jdbc.sql("""
                DELETE FROM password_reset_tokens
                WHERE id_user = :userId AND token_hash <> :consumedHash AND used_at IS NULL
                """)
                .param("userId", userId).param("consumedHash", consumedHash).update();
    }

    /** Invalidates all of the user's sessions and their linked access JWTs. */
    void revokeAllRefreshTokens(int userId, Instant now) {
        jdbc.sql("UPDATE refresh_tokens SET revoked_at = :now WHERE id_user = :userId AND revoked_at IS NULL")
                .param("userId", userId).param("now", utc(now)).update();
    }

    /** Cleanup does not determine validity: consumption always checks expiration and use. */
    int deleteExpiredOrUsedPasswordResetTokens(Instant now) {
        return jdbc.sql("DELETE FROM password_reset_tokens WHERE expires_at <= :now OR used_at IS NOT NULL")
                .param("now", utc(now)).update();
    }

    private static Account mapAccount(ResultSet row, int rowNumber) throws SQLException {
        return new Account(mapProfile(row), row.getString("hash_password"));
    }

    private static UserProfile mapProfile(ResultSet row) throws SQLException {
        return new UserProfile(row.getInt("id"), row.getString("nickname"), row.getString("email"),
                row.getString("role"), row.getInt("ranking_points"), row.getString("url_user_icon"));
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    record Account(UserProfile profile, String passwordHash) {
        @Override
        public String toString() {
            return "Account[id=" + profile.id() + "]";
        }
    }

    record AccountState(int id, String role, boolean deleted) {}
}
