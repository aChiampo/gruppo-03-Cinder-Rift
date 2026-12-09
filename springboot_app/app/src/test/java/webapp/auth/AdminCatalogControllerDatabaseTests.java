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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
@Transactional
class AdminCatalogControllerDatabaseTests {
    @Autowired private WebApplicationContext context;
    @Autowired private AuthenticationService authentication;
    @Autowired private JdbcClient jdbc;

    private MockMvc mvc;
    private AuthenticationService.IssuedSession administrator;
    private AuthenticationService.IssuedSession player;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        jdbc.sql("""
                UPDATE users SET is_deleted = true
                WHERE id_role = (SELECT id FROM roles WHERE code = 'ADMIN') AND NOT is_deleted
                """).update();
        administrator = createAccount("Catalog Admin");
        jdbc.sql("UPDATE users SET id_role = (SELECT id FROM roles WHERE code = 'ADMIN') WHERE id = :id")
                .param("id", administrator.user().id()).update();
        administrator = authentication.login(administrator.user().email(), "Test password 1");
        player = createAccount("Catalog Player");
    }

    @Test
    void createsAndListsCatalogReferencesAndProtectsAdminRoutes() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").toUpperCase();
        String code = "TST" + suffix;
        String name = "Test expansion " + suffix;
        String authorization = bearer(administrator);

        mvc.perform(get("/api/admin/catalog-lookups").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.factions").isArray())
                .andExpect(jsonPath("$.types").isArray())
                .andExpect(jsonPath("$.rarities").isArray())
                .andExpect(jsonPath("$.expansions").isArray());
        mvc.perform(get("/api/admin/catalog-lookups").header(HttpHeaders.AUTHORIZATION, bearer(player)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/expansions").header(HttpHeaders.AUTHORIZATION, bearer(player))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"FORBIDDEN\",\"name\":\"Forbidden\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/rarities").header(HttpHeaders.AUTHORIZATION, bearer(player))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"FORBIDDEN_RARITY\",\"name\":\"Forbidden rarity\"}"))
                .andExpect(status().isForbidden());

        String expansionRequest = """
                {"code":"  %s  ","name":"%s","releasedAt":"2026-12-09"}
                """.formatted(code.toLowerCase(), name);
        mvc.perform(post("/api/admin/expansions").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(expansionRequest))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.name").value(name));
        mvc.perform(get("/api/admin/expansions").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == '%s')]".formatted(code)).exists());

        String rarityCode = "CUSTOM_" + suffix;
        String rarityName = "Custom rarity " + suffix;
        String rarityRequest = """
                {"code":"  %s  ","name":"%s"}
                """.formatted(rarityCode.toLowerCase(), rarityName);
        mvc.perform(post("/api/admin/rarities").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(rarityRequest))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(rarityCode))
                .andExpect(jsonPath("$.orderIndex").isNumber());
        mvc.perform(get("/api/admin/rarities").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == '%s')]".formatted(rarityCode)).exists());
        int customRarityId = jdbc.sql("SELECT id FROM rarities WHERE code = :code")
                .param("code", rarityCode).query(Integer.class).single();
        mvc.perform(post("/api/admin/cards").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Custom rarity card %s","rarityId":%d,"artworks":[]}
                                """.formatted(suffix, customRarityId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rarity.code").value(rarityCode));
    }

    @Test
    void rejectsDuplicateExpansionValues() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").toUpperCase();
        String request = """
                {"code":"TST%s","name":"Duplicate expansion %s"}
                """.formatted(suffix, suffix);
        String authorization = bearer(administrator);
        mvc.perform(post("/api/admin/expansions").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/admin/expansions").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsDuplicateRarityValues() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").toUpperCase();
        String request = """
                {"code":"CUSTOM_%s","name":"Duplicate rarity %s"}
                """.formatted(suffix, suffix);
        String authorization = bearer(administrator);
        mvc.perform(post("/api/admin/rarities").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/admin/rarities").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isConflict());
    }

    @Test
    void createsSlotPullTypesOnlyWhenRatesTotalOneHundred() throws Exception {
        int commonId = rarityId("COMMON");
        int rareId = rarityId("RARE");
        String description = "SLOT_TEST_" + UUID.randomUUID().toString().replace("-", "").toUpperCase();
        String validRequest = """
                {"description":"%s","pull_rates":[
                    {"id_rarity":%d,"probability":50.0000},
                    {"id_rarity":%d,"probability":50.0000}
                ]}
                """.formatted(description, commonId, rareId);
        String authorization = bearer(administrator);

        mvc.perform(get("/api/admin/slot-pull-types").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk());
        mvc.perform(post("/api/admin/slot-pull-types").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(validRequest))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value(description))
                .andExpect(jsonPath("$.pull_rates.length()").value(2));
        mvc.perform(get("/api/admin/slot-pull-types").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.description == '%s')]".formatted(description)).exists());

        String invalidRequest = """
                {"description":"%s","pull_rates":[
                    {"id_rarity":%d,"probability":49.9999},
                    {"id_rarity":%d,"probability":50.0000}
                ]}
                """.formatted(description + "_INVALID", commonId, rareId);
        mvc.perform(post("/api/admin/slot-pull-types").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(invalidRequest))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/slot-pull-types").header(HttpHeaders.AUTHORIZATION, bearer(player))
                        .contentType(MediaType.APPLICATION_JSON).content(validRequest))
                .andExpect(status().isForbidden());
    }

    @Test
    void readsAndPersistsValidatedCardEffects() throws Exception {
        String authorization = bearer(administrator);
        int effectId = jdbc.sql("SELECT id FROM effects WHERE code = 'ATTACK_BONUS'")
                .query(Integer.class).single();
        mvc.perform(get("/api/admin/effects").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'ATTACK_BONUS')].parameterSpecs[0].name").value("amount"));

        String cardName = "Effect test " + UUID.randomUUID();
        String cardRequest = """
                {"name":"%s","artworks":[],"effects":[
                    {"effectId":%d,"parameters":{"amount":2}}
                ]}
                """.formatted(cardName, effectId);
        mvc.perform(post("/api/admin/cards").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(cardRequest))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.effects[0].effectId").value(effectId))
                .andExpect(jsonPath("$.effects[0].code").value("ATTACK_BONUS"))
                .andExpect(jsonPath("$.effects[0].parameters.amount").value(2));
        int cardId = jdbc.sql("SELECT id FROM cards WHERE name = :name")
                .param("name", cardName).query(Integer.class).single();
        mvc.perform(get("/api/cards/{cardId}", cardId).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effects[0].parameters.amount").value(2));
        mvc.perform(get("/api/cards").param("name", cardName)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].effects[0].effectId").value(effectId));

        String replacement = """
                {"name":"Effect replacement %s","artworks":[],"effects":[
                    {"effectId":%d,"parameters":{"amount":3},"executionOrder":2}
                ]}
                """.formatted(UUID.randomUUID(), effectId);
        mvc.perform(put("/api/admin/cards/{cardId}", cardId).header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(replacement))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effects.length()").value(1))
                .andExpect(jsonPath("$.effects[0].executionOrder").value(2))
                .andExpect(jsonPath("$.effects[0].parameters.amount").value(3));
        mvc.perform(put("/api/admin/cards/{cardId}", cardId).header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Cleared effect\",\"artworks\":[],\"effects\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effects").isEmpty());

        String invalid = """
                {"name":"Invalid effect","artworks":[],"effects":[
                    {"effectId":%d,"parameters":{}}
                ]}
                """.formatted(effectId);
        mvc.perform(post("/api/admin/cards").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest());
    }

    private int rarityId(String code) {
        return jdbc.sql("SELECT id FROM rarities WHERE code = :code AND NOT is_deleted")
                .param("code", code).query(Integer.class).single();
    }

    private AuthenticationService.IssuedSession createAccount(String nickname) {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        return authentication.register(nickname, suffix + "@example.invalid", "Test password 1");
    }

    private static String bearer(AuthenticationService.IssuedSession session) {
        return "Bearer " + session.accessToken();
    }
}
