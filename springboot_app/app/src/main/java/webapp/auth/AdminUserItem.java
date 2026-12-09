package webapp.auth;

import java.time.Instant;

/** A user account exposed to administrators. */
public record AdminUserItem(
        int id,
        String nickname,
        String email,
        String role,
        int rankingPoints,
        String iconUrl,
        Instant registrationDate,
        boolean deleted) {
}
