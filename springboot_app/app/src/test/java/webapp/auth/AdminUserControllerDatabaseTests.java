package webapp.auth;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
@Transactional
class AdminUserControllerDatabaseTests {
    @Autowired private WebApplicationContext context;
    @Autowired private AuthenticationService authentication;
    @Autowired private JdbcClient jdbc;

    private MockMvc mvc;
    private AuthenticationService.IssuedSession administrator;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        jdbc.sql("""
                UPDATE users SET is_deleted = true
                WHERE id_role = (SELECT id FROM roles WHERE code = 'ADMIN') AND NOT is_deleted
                """).update();
        administrator = createAdministrator("Admin Operator");
    }

    @Test
    void requiresAnAdministratorRole() throws Exception {
        AuthenticationService.IssuedSession player = createUser("Ordinary Player");

        mvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, bearer(player)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, bearer(administrator)))
                .andExpect(status().isOk());
    }

    @Test
    void searchesFiltersDeletedUsersAndPaginatesInIdOrder() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String prefix = "Search-" + suffix;
        AuthenticationService.IssuedSession first = createUser(prefix + "-Alpha", "email-alpha-" + suffix);
        AuthenticationService.IssuedSession second = createUser(prefix + "-Beta", "email-beta-" + suffix);
        AuthenticationService.IssuedSession third = createUser(prefix + "-Gamma", "email-gamma-" + suffix);
        AuthenticationService.IssuedSession deleted = createUser(prefix + "-Deleted", "email-deleted-" + suffix);
        jdbc.sql("UPDATE users SET id_role = (SELECT id FROM roles WHERE code = 'ADMIN') WHERE id = :id")
                .param("id", second.user().id()).update();
        jdbc.sql("UPDATE users SET is_deleted = true WHERE id = :id")
                .param("id", deleted.user().id()).update();
        String authorization = bearer(administrator);

        mvc.perform(get("/api/admin/users").param("query", prefix.toUpperCase()).param("page", "0").param("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(first.user().id()))
                .andExpect(jsonPath("$.items[1].id").value(second.user().id()))
                .andExpect(jsonPath("$.items[1].role").value("ADMIN"))
                .andExpect(jsonPath("$.items[0].registrationDate").isNotEmpty())
                .andExpect(jsonPath("$.items[0].deleted").value(false))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        mvc.perform(get("/api/admin/users").param("query", prefix).param("page", "1").param("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(third.user().id()));

        mvc.perform(get("/api/admin/users").param("query", "EMAIL-BETA-" + suffix).param("role", "ADMIN")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(second.user().id()));

        mvc.perform(get("/api/admin/users").param("query", prefix).param("includeDeleted", "true")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.items[3].id").value(deleted.user().id()))
                .andExpect(jsonPath("$.items[3].deleted").value(true));

        mvc.perform(get("/api/admin/users").param("role", "OTHER")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/users").param("query", "x".repeat(101))
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/users").param("size", "101")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/users").param("page", "-1")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/users").param("size", "0")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
    }

    @Test
    void promotesAndDemotesUsersAndRejectsRoleChangesForTheCaller() throws Exception {
        AuthenticationService.IssuedSession target = createUser("Role Target");
        String authorization = bearer(administrator);

        mvc.perform(patch("/api/admin/users/{userId}/role", target.user().id())
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(target.user().id()))
                .andExpect(jsonPath("$.role").value("ADMIN"));

        mvc.perform(patch("/api/admin/users/{userId}/role", target.user().id())
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"USER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"));

        mvc.perform(patch("/api/admin/users/{userId}/role", administrator.user().id())
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"USER\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/admin/users/{userId}/role", target.user().id())
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"OTHER\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/admin/users/{userId}/role", Integer.MAX_VALUE)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/admin/users/{userId}/role", 0)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletesThroughTheAccountCleanupFlowWithBearerOnlyAndPreservesTheLastAdmin() throws Exception {
        AuthenticationService.IssuedSession target = createUser("Delete Target");
        String authorization = bearer(administrator);

        mvc.perform(delete("/api/admin/users/{userId}", target.user().id())
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNoContent());
        assertDeleted(target.user().id());
        mvc.perform(get("/api/auth/user/me").header(HttpHeaders.AUTHORIZATION, bearer(target)))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/admin/users/{userId}", target.user().id())
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/admin/users/{userId}", administrator.user().id())
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isConflict());
        assertNotDeleted(administrator.user().id());
        mvc.perform(delete("/api/admin/users/{userId}", 0)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
    }

    private AuthenticationService.IssuedSession createAdministrator(String nickname) {
        AuthenticationService.IssuedSession user = createUser(nickname);
        jdbc.sql("UPDATE users SET id_role = (SELECT id FROM roles WHERE code = 'ADMIN') WHERE id = :id")
                .param("id", user.user().id()).update();
        return authentication.login(user.user().email(), "Test password 1");
    }

    private AuthenticationService.IssuedSession createUser(String nickname) {
        return createUser(nickname, UUID.randomUUID().toString().replace("-", ""));
    }

    private AuthenticationService.IssuedSession createUser(String nickname, String emailPrefix) {
        return authentication.register(nickname, emailPrefix + "@example.invalid", "Test password 1");
    }

    private void assertDeleted(int userId) {
        boolean deleted = jdbc.sql("SELECT is_deleted FROM users WHERE id = :id")
                .param("id", userId).query(Boolean.class).single();
        org.assertj.core.api.Assertions.assertThat(deleted).isTrue();
    }

    private void assertNotDeleted(int userId) {
        boolean deleted = jdbc.sql("SELECT is_deleted FROM users WHERE id = :id")
                .param("id", userId).query(Boolean.class).single();
        org.assertj.core.api.Assertions.assertThat(deleted).isFalse();
    }

    private static String bearer(AuthenticationService.IssuedSession session) {
        return "Bearer " + session.accessToken();
    }
}
