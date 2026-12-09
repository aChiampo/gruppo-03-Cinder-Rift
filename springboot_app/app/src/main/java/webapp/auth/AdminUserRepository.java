package webapp.auth;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import webapp.card.CardPage;

/** Reads and updates administrator-visible user account data. */
@Repository
class AdminUserRepository {
    private static final String USER_COLUMNS = """
            u.id, u.nickname, u.email, r.code AS role, u.ranking_points,
            u.url_user_icon, u.registration_date, u.is_deleted
            """;

    private final JdbcClient jdbc;

    AdminUserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    CardPage<AdminUserItem> findUsers(String query, String role, boolean includeDeleted, int page, int size) {
        String pattern = query == null ? "" : "%" + escapeLike(query) + "%";
        long offset = (long) page * size;
        long totalElements = jdbc.sql("""
                SELECT count(*)
                FROM users u
                JOIN roles r ON r.id = u.id_role
                WHERE r.code IN ('USER', 'ADMIN')
                  AND (:includeDeleted OR NOT u.is_deleted)
                  AND (NOT :filterByRole OR r.code = :role)
                  AND (NOT :filterByQuery OR
                       u.nickname ILIKE :pattern ESCAPE '\\' OR u.email ILIKE :pattern ESCAPE '\\')
                """)
                .param("includeDeleted", includeDeleted)
                .param("filterByRole", role != null)
                .param("role", role == null ? "" : role)
                .param("filterByQuery", query != null)
                .param("pattern", pattern)
                .query(Long.class)
                .single();
        List<AdminUserItem> items = jdbc.sql("""
                SELECT %s
                FROM users u
                JOIN roles r ON r.id = u.id_role
                WHERE r.code IN ('USER', 'ADMIN')
                  AND (:includeDeleted OR NOT u.is_deleted)
                  AND (NOT :filterByRole OR r.code = :role)
                  AND (NOT :filterByQuery OR
                       u.nickname ILIKE :pattern ESCAPE '\\' OR u.email ILIKE :pattern ESCAPE '\\')
                ORDER BY u.id ASC
                LIMIT :size OFFSET :offset
                """.formatted(USER_COLUMNS))
                .param("includeDeleted", includeDeleted)
                .param("filterByRole", role != null)
                .param("role", role == null ? "" : role)
                .param("filterByQuery", query != null)
                .param("pattern", pattern)
                .param("size", size)
                .param("offset", offset)
                .query(AdminUserRepository::mapAdminUser)
                .list();
        int totalPages = totalElements == 0 ? 0 : Math.toIntExact((totalElements + size - 1) / size);
        return new CardPage<>(items, page, size, totalElements, totalPages);
    }

    List<AdminUserItem> lockActiveUsers(int callerId, int targetId) {
        return jdbc.sql("""
                SELECT %s
                FROM users u
                JOIN roles r ON r.id = u.id_role
                WHERE u.id IN (:userIds) AND NOT u.is_deleted AND r.code IN ('USER', 'ADMIN')
                ORDER BY u.id
                FOR UPDATE OF u
                """.formatted(USER_COLUMNS))
                .param("userIds", List.of(callerId, targetId).stream().distinct().toList())
                .query(AdminUserRepository::mapAdminUser)
                .list();
    }

    Optional<AdminUserItem> findById(int userId) {
        return jdbc.sql("""
                SELECT %s
                FROM users u
                JOIN roles r ON r.id = u.id_role
                WHERE u.id = :userId AND r.code IN ('USER', 'ADMIN')
                """.formatted(USER_COLUMNS))
                .param("userId", userId)
                .query(AdminUserRepository::mapAdminUser)
                .optional();
    }

    void updateRole(int userId, String role) {
        int roleId = jdbc.sql("SELECT id FROM roles WHERE code = :role")
                .param("role", role)
                .query(Integer.class)
                .optional()
                .orElseThrow(() -> new IllegalStateException("The requested role is missing"));
        int updated = jdbc.sql("UPDATE users SET id_role = :roleId WHERE id = :userId AND NOT is_deleted")
                .param("roleId", roleId)
                .param("userId", userId)
                .update();
        if (updated != 1) {
            throw new IllegalStateException("The locked active user is missing");
        }
    }

    private static String escapeLike(String query) {
        return query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static AdminUserItem mapAdminUser(ResultSet row, int rowNumber) throws SQLException {
        OffsetDateTime registrationDate = row.getObject("registration_date", OffsetDateTime.class);
        return new AdminUserItem(
                row.getInt("id"),
                row.getString("nickname"),
                row.getString("email"),
                row.getString("role"),
                row.getInt("ranking_points"),
                row.getString("url_user_icon"),
                registrationDate.toInstant(),
                row.getBoolean("is_deleted"));
    }
}
