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
import webapp.friendship.FriendshipService;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
@Transactional
class UserControllerDatabaseTests {
    @Autowired private WebApplicationContext context;
    @Autowired private AuthenticationService authentication;
    @Autowired private FriendshipService friendships;
    @Autowired private JdbcClient jdbc;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void readsAndUpdatesProfilesUsingTheAuthenticatedIdentity() throws Exception {
        AuthenticationService.IssuedSession caller = createUser();
        AuthenticationService.IssuedSession target = createUser();
        String authorization = bearer(caller);

        mvc.perform(get("/api/auth/user/me").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(caller.user().id()))
                .andExpect(jsonPath("$.email").value(caller.user().email()));

        mvc.perform(get("/api/users/{userId}", target.user().id()).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(target.user().id()))
                .andExpect(jsonPath("$.nickname").value(target.user().nickname()))
                .andExpect(jsonPath("$.rankingPoints").value(1000))
                .andExpect(jsonPath("$.registrationDate").isNotEmpty())
                .andExpect(jsonPath("$.email").doesNotExist());

        mvc.perform(patch("/api/users/me").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nickname": " Updated Player ",
                                  "email": " Updated@Example.Invalid ",
                                  "iconUrl": ""
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(caller.user().id()))
                .andExpect(jsonPath("$.nickname").value("Updated Player"))
                .andExpect(jsonPath("$.email").value("updated@example.invalid"))
                .andExpect(jsonPath("$.iconUrl").value(org.hamcrest.Matchers.nullValue()));

        jdbc.sql("UPDATE users SET is_deleted = true WHERE id = :userId")
                .param("userId", target.user().id())
                .update();
        mvc.perform(get("/api/users/{userId}", target.user().id()).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/users/{userId}", Integer.MAX_VALUE).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsBlankNicknameAndConflictingEmail() throws Exception {
        AuthenticationService.IssuedSession caller = createUser();
        AuthenticationService.IssuedSession other = createUser();
        String authorization = bearer(caller);

        mvc.perform(patch("/api/users/me").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"   \"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(patch("/api/users/me").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"" + "x".repeat(51) + "\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(patch("/api/users/me").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + other.user().email() + "\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsAConflictingNickname() throws Exception {
        AuthenticationService.IssuedSession caller = createUser();
        AuthenticationService.IssuedSession other = createUser();

        mvc.perform(patch("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(caller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"" + other.user().nickname() + "\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void searchesActiveUsersByCaseInsensitivePrefixWithRelationshipAndExactMatchPriority() throws Exception {
        AuthenticationService.IssuedSession caller = register("Rift Caller");
        AuthenticationService.IssuedSession exact = register("Rift");
        AuthenticationService.IssuedSession outgoing = register("Rift Alpha");
        AuthenticationService.IssuedSession incoming = register("Rift Beta");
        AuthenticationService.IssuedSession friend = register("Rift Gamma");
        AuthenticationService.IssuedSession deleted = register("Rift Removed");
        friendships.send(caller.user().id(), outgoing.user().id());
        friendships.send(incoming.user().id(), caller.user().id());
        friendships.send(caller.user().id(), friend.user().id());
        friendships.accept(friend.user().id(), caller.user().id());
        jdbc.sql("UPDATE users SET is_deleted = true WHERE id = :id")
                .param("id", deleted.user().id()).update();

        mvc.perform(get("/api/users/search").param("nickname", "rift"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/search").param("nickname", " rIfT ").param("limit", "10")
                        .header(HttpHeaders.AUTHORIZATION, bearer(caller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(4))
                .andExpect(jsonPath("$.items[0].userId").value(exact.user().id()))
                .andExpect(jsonPath("$.items[0].nickname").value("Rift"))
                .andExpect(jsonPath("$.items[0].iconUrl").hasJsonPath())
                .andExpect(jsonPath("$.items[0].relationship").value("none"))
                .andExpect(jsonPath("$.items[?(@.userId == %d)].relationship"
                        .formatted(outgoing.user().id())).value(org.hamcrest.Matchers.contains("outgoing_pending")))
                .andExpect(jsonPath("$.items[?(@.userId == %d)].relationship"
                        .formatted(incoming.user().id())).value(org.hamcrest.Matchers.contains("incoming_pending")))
                .andExpect(jsonPath("$.items[?(@.userId == %d)].relationship"
                        .formatted(friend.user().id())).value(org.hamcrest.Matchers.contains("friends")));

        mvc.perform(get("/api/users/search").param("nickname", "rift").param("limit", "1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(caller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].userId").value(exact.user().id()));

        mvc.perform(get("/v3/api-docs").header(HttpHeaders.AUTHORIZATION, bearer(caller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/users/search'].get").exists());
    }

    @Test
    void treatsNicknameSearchWildcardsLiterallyAndRejectsInvalidLimits() throws Exception {
        AuthenticationService.IssuedSession caller = register("Wildcard Caller");
        AuthenticationService.IssuedSession percent = register("Wild%Literal");
        register("WildXLiteral");
        AuthenticationService.IssuedSession underscore = register("Under_Score");
        register("UnderXScore");
        AuthenticationService.IssuedSession slash = register("Back\\Slash");
        register("BackXSlash");
        String authorization = bearer(caller);

        mvc.perform(get("/api/users/search").param("nickname", "wild%").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].userId").value(percent.user().id()));
        mvc.perform(get("/api/users/search").param("nickname", "under_").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].userId").value(underscore.user().id()));
        mvc.perform(get("/api/users/search").param("nickname", "back\\").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].userId").value(slash.user().id()));
        mvc.perform(get("/api/users/search").param("nickname", "wild").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(2));
        mvc.perform(get("/api/users/search").param("nickname", "wild").param("limit", "0")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/users/search").param("nickname", "wild").param("limit", "21")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/users/search").param("nickname", " ")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/users/search").param("nickname", "x".repeat(51))
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
    }

    private AuthenticationService.IssuedSession createUser() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        return authentication.register("Player-" + suffix, suffix + "@example.invalid", "Test password 1");
    }

    private AuthenticationService.IssuedSession register(String nickname) {
        return authentication.register(nickname, UUID.randomUUID() + "@example.invalid", "Test password 1");
    }

    private static String bearer(AuthenticationService.IssuedSession session) {
        return "Bearer " + session.accessToken();
    }
}
