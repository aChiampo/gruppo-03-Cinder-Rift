package webapp.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;

/** Owns account creation and deletion, password recovery, and browser session transactions. */
@Service
class AuthenticationService {
    static final String ISSUER = "cinder-rift";
    static final String SESSION_CLAIM = "sid";

    private static final Pattern REFRESH_TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final int BCRYPT_MAX_BYTES = 72;
    private static final Duration PASSWORD_RESET_LIFETIME = Duration.ofMinutes(10);

    private final AccountRepository accounts;
    private final StartingResourcesService startingResources;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwtEncoder;
    private final Clock clock;
    private final Duration accessLifetime;
    private final Duration refreshLifetime;
    private final SecureRandom random = new SecureRandom();
    private final String dummyPasswordHash;

    AuthenticationService(AccountRepository accounts, StartingResourcesService startingResources,
            PasswordEncoder passwords, JwtEncoder jwtEncoder,
            Clock clock, @Value("${app.security.access-token-lifetime:15m}") Duration accessLifetime,
            @Value("${app.security.refresh-token-lifetime:14d}") Duration refreshLifetime) {
        if (accessLifetime.toSeconds() < 1 || refreshLifetime.compareTo(accessLifetime) < 0) {
            throw new IllegalArgumentException("Token lifetimes must be positive and refresh must last at least as long as access");
        }
        this.accounts = accounts;
        this.startingResources = startingResources;
        this.passwords = passwords;
        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        this.accessLifetime = accessLifetime;
        this.refreshLifetime = refreshLifetime;
        this.dummyPasswordHash = passwords.encode(UUID.randomUUID().toString());
    }

    /**
     * Registers a player with starting resources, a playable deck, and a first session atomically.
     *
     * @param nickname validated display name, before trimming
     * @param email validated email address, before normalization
     * @param password validated plain-text password to hash with BCrypt
     * @return the credentials and profile for the new session
     * @throws ResponseStatusException if the password exceeds BCrypt's byte limit or the email or nickname is taken
     */
    @Transactional
    public IssuedSession register(String nickname, String email, String password) {
        validatePasswordLength(password);
        UserProfile user = accounts.insertPlayer(nickname.strip(), canonicalEmail(email), passwords.encode(password))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Email or nickname is already in use"));
        startingResources.grant(user.id());
        return issueSession(user, clock.instant());
    }

    /**
     * Starts an independent session for an active account using its email and password.
     *
     * @param email validated email address, before normalization
     * @param password plain-text password supplied for authentication
     * @return the credentials and profile for the new session
     * @throws ResponseStatusException if the password exceeds BCrypt's byte limit or the credentials are invalid
     */
    @Transactional
    public IssuedSession login(String email, String password) {
        validatePasswordLength(password);
        // Verify the current hash after the shared user lock, so reset cannot race session issuance.
        var account = accounts.lockByEmail(canonicalEmail(email));
        // Run BCrypt for unknown and deleted accounts too, reducing the timing difference from a wrong password.
        String hash = account.map(AccountRepository.Account::passwordHash).orElse(dummyPasswordHash);
        if (!passwords.matches(password, hash) || account.isEmpty()) {
            throw unauthorized("Invalid credentials");
        }
        return issueSession(account.orElseThrow().profile(), clock.instant());
    }

    /**
     * Consumes one usable refresh token and issues its replacement in the same transaction.
     * A failure to issue the replacement rolls back the revocation.
     *
     * @param refreshToken opaque token from the browser cookie, or {@code null} when absent
     * @return the replacement credentials and the current profile
     * @throws ResponseStatusException if the token is unusable or its account is inactive
     */
    @Transactional
    public IssuedSession renew(String refreshToken) {
        if (!isRefreshToken(refreshToken)) {
            throw unauthorized("Invalid refresh token");
        }
        String hash = hashToken(refreshToken);
        // Lock the account before touching the token row. Read the time after any wait for the lock.
        UserProfile user = accounts.findRefreshTokenOwner(hash).flatMap(accounts::lockActiveProfile)
                .orElseThrow(() -> unauthorized("Invalid refresh token"));
        Instant now = clock.instant();
        if (!accounts.revokeRefreshToken(hash, now)) {
            throw unauthorized("Invalid refresh token");
        }
        return issueSession(user, now);
    }

    /**
     * Revokes the presented session and its linked access token. Repeating the operation is safe.
     *
     * @param refreshToken opaque token from the browser cookie, or {@code null} when absent
     */
    public void revoke(String refreshToken) {
        if (isRefreshToken(refreshToken)) {
            accounts.revokeRefreshToken(hashToken(refreshToken), clock.instant());
        }
    }

    /**
     * Soft-deletes an account and invalidates its sessions and recovery links atomically.
     * USER may delete themselves; ADMIN may delete any account, including another ADMIN.
     *
     * @param caller the authenticated principal, rechecked under the database locks
     * @param userId the target account ID
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteAccount(UserProfile caller, int userId) {
        deleteAccount(caller, userId, false);
    }

    /**
     * Soft-deletes an account through the F01 cleanup flow without removing the last active administrator.
     *
     * @param caller the authenticated administrator
     * @param userId the target account ID
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteAccountPreservingLastAdmin(UserProfile caller, int userId) {
        if (userId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User ID must be positive");
        }
        accounts.lockAdministratorRole();
        deleteAccount(caller, userId, true);
    }

    private void deleteAccount(UserProfile caller, int userId, boolean preserveLastAdmin) {
        if (userId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User ID must be positive");
        }
        // Reject another user's target before looking it up, then recheck the current role under lock.
        if (!"ADMIN".equals(caller.role()) && caller.id() != userId) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account deletion is not permitted");
        }
        var locked = accounts.lockAccountsForDeletion(caller.id(), userId);
        var currentCaller = locked.stream().filter(account -> account.id() == caller.id())
                .filter(account -> !account.deleted())
                .filter(account -> "ADMIN".equals(account.role()) || "USER".equals(account.role()))
                .findFirst().orElseThrow(() -> unauthorized("The account is no longer active"));
        if (!"ADMIN".equals(currentCaller.role()) && caller.id() != userId) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account deletion is not permitted");
        }
        if (locked.stream().noneMatch(account -> account.id() == userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
        }
        var target = locked.stream().filter(account -> account.id() == userId).findFirst().orElseThrow();
        if (preserveLastAdmin && target.deleted()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
        }
        if (preserveLastAdmin && "ADMIN".equals(target.role())
                && accounts.countActiveAdministrators() <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The last active administrator cannot be deleted");
        }
        Instant now = clock.instant();
        accounts.revokeAllRefreshTokens(userId, now);
        accounts.deletePasswordResetTokens(userId);
        accounts.deleteFriendships(userId);
        accounts.deleteOpenTrades(caller.id(), userId, locked);
        accounts.deleteBattleRewards(userId);
        accounts.markDeleted(userId);
    }

    /** Creates a ten-minute recovery token without invalidating previously issued tokens. */
    @Transactional
    public void requestPasswordReset(String email) {
        var account = accounts.lockByEmail(canonicalEmail(email));
        if (account.isEmpty()) {
            return;
        }
        byte[] tokenBytes = new byte[32];
        random.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        Instant now = clock.instant();
        accounts.insertPasswordResetToken(account.orElseThrow().profile().id(), hashToken(token),
                now, now.plus(PASSWORD_RESET_LIFETIME));
        // TODO [issue-pending]: after commit, render the recovery email with Thymeleaf and deliver token.
        // Delivery, reset-link construction and retries are deferred to docs/BackEnd/invio-mail.md.
    }

    /** Changes the password, consumes recovery links and revokes sessions in one database transaction. */
    @Transactional
    public void resetPassword(String token, String newPassword) {
        validatePasswordLength(newPassword);
        if (!isRefreshToken(token)) {
            throw invalidPasswordReset();
        }
        String hash = hashToken(token);
        UserProfile user = accounts.findPasswordResetTokenOwner(hash).flatMap(accounts::lockActiveProfile)
                .orElseThrow(AuthenticationService::invalidPasswordReset);
        // Read the cutoff after acquiring the user lock, including any wait behind another transaction.
        Instant now = clock.instant();
        if (!accounts.consumePasswordResetToken(user.id(), hash, now)) {
            throw invalidPasswordReset();
        }
        accounts.updatePassword(user.id(), passwords.encode(newPassword));
        accounts.deleteOtherPasswordResetTokens(user.id(), hash);
        accounts.revokeAllRefreshTokens(user.id(), now);
        // TODO [issue-pending]: after commit, render and send a password-change notification with Thymeleaf.
        // No session is issued here; the caller can sign in using the regular password-login endpoint.
    }

    private static ResponseStatusException invalidPasswordReset() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid password reset token");
    }

    private IssuedSession issueSession(UserProfile user, Instant now) {
        byte[] tokenBytes = new byte[32];
        random.nextBytes(tokenBytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        // The persisted digest locates the refresh token. The row ID lets rotation or logout invalidate the JWT.
        int sessionId = accounts.insertRefreshToken(user.id(), hashToken(refreshToken), now, now.plus(refreshLifetime));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(user.getName())
                .claim(SESSION_CLAIM, Integer.toString(sessionId))
                .issuedAt(now)
                .expiresAt(now.plus(accessLifetime))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedSession(accessToken, accessLifetime.toSeconds(), user, refreshToken, refreshLifetime);
    }

    private static String canonicalEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static void validatePasswordLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password exceeds 72 UTF-8 bytes");
        }
    }

    private static boolean isRefreshToken(String token) {
        return token != null && REFRESH_TOKEN.matcher(token).matches();
    }

    private static String hashToken(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static ResponseStatusException unauthorized(String reason) {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, reason);
    }

    /** Internal result carrying both credentials so the controller can send the refresh token only as a cookie. */
    record IssuedSession(String accessToken, long expiresIn, UserProfile user, String refreshToken,
            Duration refreshLifetime) {
        @Override
        public String toString() {
            return "IssuedSession[userId=" + user.id() + "]";
        }
    }
}
