package webapp.card;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
@Transactional
class CardCollectionControllerDatabaseTests {
    @Autowired private WebApplicationContext context;
    @Autowired private JdbcClient jdbc;
    private static final JsonMapper objectMapper = JsonMapper.builder().build();

    private MockMvc mvc;
    private TestSession owner;
    private TestSession otherUser;
    private DemoCardFixtures.Fixture fixture;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        owner = createUser();
        otherUser = createUser();
        fixture = DemoCardFixtures.seed(jdbc, owner.userId());
    }

    @Test
    void requiresAuthenticationForCatalogAndCollection() throws Exception {
        mvc.perform(get("/api/cards"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me/collections"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsCatalogFieldsAndEveryArtworkVariant() throws Exception {
        mvc.perform(get("/api/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("name", "Demo Creature R1-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(fixture.firstCardId()))
                .andExpect(jsonPath("$.items[0].name").value("Demo Creature R1-01"))
                .andExpect(jsonPath("$.items[0].faction.code").value("SAP"))
                .andExpect(jsonPath("$.items[0].rarity.code").value("COMMON"))
                .andExpect(jsonPath("$.items[0].energyCost").value(1))
                .andExpect(jsonPath("$.items[0].attack").value(3))
                .andExpect(jsonPath("$.items[0].defense").value(3))
                .andExpect(jsonPath("$.items[0].power").value(1))
                .andExpect(jsonPath("$.items[0].type.code").value("CREATURE"))
                .andExpect(jsonPath("$.items[0].expansion.code").value("DEMO_FIXTURE"))
                .andExpect(jsonPath("$.items[0].artworks.length()").value(2))
                .andExpect(jsonPath("$.items[0].artworks[0].cardArtId").isNumber())
                .andExpect(jsonPath("$.items[0].artworks[0].imageUrl")
                        .value("https://example.invalid/demo/cards/" + fixture.firstCardId() + "-alternate.svg"));
    }

    @Test
    void showsAllSeededExpansionsAndTheirCardProfiles() throws Exception {
        for (String expansion : new String[]{"CR01", "CR02", "CR03"}) {
            mvc.perform(get("/api/cards")
                            .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                            .param("expansion", expansion)
                            .param("size", "100"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(30));
        }

        String catalog = mvc.perform(get("/api/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("expansion", "CR02")
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode items = objectMapper.readTree(catalog).path("items");
        JsonNode seededCard = null;
        for (JsonNode item : items) {
            if (item.path("name").asText().equals("Rivet Scavenger")) {
                seededCard = item;
                break;
            }
        }
        assertThat(seededCard).isNotNull();
        assertThat(seededCard.path("rarity").path("code").asText()).isEqualTo("COMMON");

        String profile = mvc.perform(get("/api/cards/{cardId}", seededCard.path("id").asInt())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(profile).path("rarity").path("code").asText()).isEqualTo("COMMON");
    }

    @Test
    void appliesCatalogFiltersAndStablePagination() throws Exception {
        mvc.perform(get("/api/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("faction", "cyb")
                        .param("rarity", "common")
                        .param("type", "creature")
                        .param("expansion", "demo_fixture")
                        .param("energyMin", "1")
                        .param("energyMax", "2")
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].faction.code").value("CYB"))
                .andExpect(jsonPath("$.items[0].rarity.code").value("COMMON"));

        mvc.perform(get("/api/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("expansion", "demo_fixture")
                        .param("sort", "power")
                        .param("direction", "desc")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(fixture.cardCount()))
                .andExpect(jsonPath("$.totalPages").value(fixture.cardCount()))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].rarity.code").value("LEGENDARY"))
                .andExpect(jsonPath("$.items[0].power").value(5));
    }

    @Test
    void returnsOnlyAuthenticatedUsersOwnCollectionWithCopiesPerArtwork() throws Exception {
        mvc.perform(get("/api/users/me/collections")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("name", "Demo Creature R1-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].cardId").value(fixture.firstCardId()))
                .andExpect(jsonPath("$.items[0].cardArtId").value(fixture.firstArtworkId()))
                .andExpect(jsonPath("$.items[0].ownedReplica").value(2))
                .andExpect(jsonPath("$.items[0].tradableReplica").value(1))
                .andExpect(jsonPath("$.items[1].cardArtId").value(fixture.alternateArtworkId()))
                .andExpect(jsonPath("$.items[1].ownedReplica").value(1))
                .andExpect(jsonPath("$.items[1].tradableReplica").value(0));

        mvc.perform(get("/api/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("name", "Demo Equipment 05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(fixture.unownedCardId()));

        mvc.perform(get("/api/users/me/collections")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("name", "Demo Equipment 05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items").isEmpty());

        mvc.perform(get("/api/users/me/collections")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items").isEmpty());

        mvc.perform(get("/api/users/{userId}/collections", owner.userId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherUser)))
                .andExpect(status().isNotFound());
    }

    @Test
    void returnsCollectionArtworkOnlyToItsOwner() throws Exception {
        mvc.perform(get("/api/users/me/collections/{cardId}/{cardArtId}",
                        fixture.firstCardId(), fixture.firstArtworkId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cardId").value(fixture.firstCardId()))
                .andExpect(jsonPath("$.cardArtId").value(fixture.firstArtworkId()))
                .andExpect(jsonPath("$.ownedReplica").value(2));

        mvc.perform(get("/api/users/me/collections/{cardId}/{cardArtId}",
                        fixture.firstCardId(), fixture.firstArtworkId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherUser)))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminCanCreateReplaceAndSoftDeleteUnusedCards() throws Exception {
        promoteToAdmin(owner);
        String createRequest = """
                {"name":"Backoffice Card","artworks":[
                    {"artCode":"STANDARD","imageUrl":"https://example.invalid/backoffice-card.svg"}
                ]}
                """;
        MvcResult created = mvc.perform(post("/api/admin/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Backoffice Card"))
                .andExpect(jsonPath("$.artworks[0].artCode").value("STANDARD"))
                .andReturn();
        int cardId = objectMapper.readTree(created.getResponse().getContentAsString()).path("id").asInt();

        mvc.perform(put("/api/admin/cards/{cardId}", cardId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Revised Card","artworks":[]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Revised Card"))
                .andExpect(jsonPath("$.artworks").isEmpty());

        mvc.perform(delete("/api/admin/cards/{cardId}", cardId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/cards/{cardId}", cardId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("name", "Revised Card"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void adminCanCreateAllFourArtworkTypes() throws Exception {
        promoteToAdmin(owner);
        mvc.perform(post("/api/admin/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Four artwork types","artworks":[
                                  {"artCode":"STANDARD"}, {"artCode":"EXTENDED_ART"},
                                  {"artCode":"FULL_ART"}, {"artCode":"ALTERNATE_ART"}
                                ]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.artworks.length()").value(4));
    }

    @Test
    void adminCannotCreateUnsupportedArtworkTypes() throws Exception {
        promoteToAdmin(owner);
        for (String code : new String[]{"SHOWCASE", "default", "standard", "ALTERNATE", "LV2", ""}) {
            mvc.perform(post("/api/admin/cards")
                            .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"name":"Rejected artwork type","artworks":[{"artCode":"%s"}]}
                                    """.formatted(code)))
                    .andExpect(status().isBadRequest());
        }
        assertThat(jdbc.sql("SELECT count(*) FROM cards WHERE name = 'Rejected artwork type'")
                .query(Integer.class).single()).isZero();
    }

    @Test
    void adminCannotModifyCardsAlreadyOwnedByPlayersAndUsersCannotUseBackoffice() throws Exception {
        mvc.perform(post("/api/admin/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Forbidden Card","artworks":[]}
                                """))
                .andExpect(status().isForbidden());

        promoteToAdmin(owner);
        mvc.perform(delete("/api/admin/cards/{cardId}", fixture.firstCardId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isConflict());
    }

    @Test
    void everyCardMutationRequiresAdminAndRejectsAnonymousCallers() throws Exception {
        promoteToAdmin(owner);
        int cardId = fixture.unownedCardId();
        String request = """
                {"name":"Changed card","artworks":[]}
                """;

        mvc.perform(post("/api/admin/cards").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/admin/cards/{cardId}", cardId)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/admin/cards/{cardId}", cardId))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/admin/cards").header(HttpHeaders.AUTHORIZATION, bearer(otherUser))
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/cards/{cardId}", cardId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherUser))
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/cards/{cardId}", cardId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherUser)))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsInvalidRequestsMissingCardsAndDuplicateArtworkUrls() throws Exception {
        promoteToAdmin(owner);
        mvc.perform(post("/api/admin/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":" ","artworks":[]}
                                """))
                .andExpect(status().isBadRequest());

        int cardId = fixture.unownedCardId();
        mvc.perform(put("/api/admin/cards/{cardId}", cardId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Invalid replacement","typeId":2147483647,"artworks":[]}
                                """))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.sql("SELECT name FROM cards WHERE id = :id")
                .param("id", cardId).query(String.class).single()).isEqualTo("Demo Equipment 05");

        String reusedUrl = "https://example.invalid/demo/cards/" + fixture.firstCardId() + "-standard.svg";
        mvc.perform(post("/api/admin/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Duplicate artwork URL","artworks":[
                                    {"artCode":"STANDARD","imageUrl":"%s"}
                                ]}
                                """.formatted(reusedUrl)))
                .andExpect(status().isConflict());
        assertThat(jdbc.sql("SELECT count(*) FROM cards WHERE name = 'Duplicate artwork URL'")
                .query(Integer.class).single()).isZero();

        mvc.perform(put("/api/admin/cards/{cardId}", Integer.MAX_VALUE)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Missing card","artworks":[]}
                                """))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/admin/cards/{cardId}", Integer.MAX_VALUE)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/admin/cards/{cardId}", 0)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsReplacementAndDeletionForCardsInCollectionsOrDecksWithoutChangingThem() throws Exception {
        promoteToAdmin(owner);
        String replacement = """
                {"name":"Must not be applied","artworks":[]}
                """;

        int collectedCard = fixture.firstCardId();
        mvc.perform(put("/api/admin/cards/{cardId}", collectedCard)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(replacement))
                .andExpect(status().isConflict());
        mvc.perform(delete("/api/admin/cards/{cardId}", collectedCard)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isConflict());
        assertThat(jdbc.sql("SELECT name FROM cards WHERE id = :id")
                .param("id", collectedCard).query(String.class).single()).isEqualTo("Demo Creature R1-01");
        assertThat(jdbc.sql("SELECT is_deleted FROM cards WHERE id = :id")
                .param("id", collectedCard).query(Boolean.class).single()).isFalse();
        assertThat(jdbc.sql("SELECT count(*) FROM cards_arts WHERE id_card = :id")
                .param("id", collectedCard).query(Integer.class).single()).isEqualTo(2);
        assertThat(jdbc.sql("SELECT count(*) FROM collections WHERE id_card = :id")
                .param("id", collectedCard).query(Integer.class).single()).isEqualTo(2);

        int deckCard = fixture.unownedCardId();
        int deckId = jdbc.sql("INSERT INTO decks (id_user) VALUES (:userId) RETURNING id")
                .param("userId", owner.userId()).query(Integer.class).single();
        int artworkId = jdbc.sql("SELECT id_art FROM cards_arts WHERE id_card = :id AND art_code = 'STANDARD'")
                .param("id", deckCard).query(Integer.class).single();
        jdbc.sql("""
                INSERT INTO decks_cards (id_deck, id_card, id_card_art, destination)
                VALUES (:deckId, :cardId, :artworkId, 'ROUND1')
                """).param("deckId", deckId).param("cardId", deckCard).param("artworkId", artworkId).update();

        mvc.perform(put("/api/admin/cards/{cardId}", deckCard)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(replacement))
                .andExpect(status().isConflict());
        mvc.perform(delete("/api/admin/cards/{cardId}", deckCard)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isConflict());
        assertThat(jdbc.sql("SELECT name FROM cards WHERE id = :id")
                .param("id", deckCard).query(String.class).single()).isEqualTo("Demo Equipment 05");
        assertThat(jdbc.sql("SELECT is_deleted FROM cards WHERE id = :id")
                .param("id", deckCard).query(Boolean.class).single()).isFalse();
        assertThat(jdbc.sql("SELECT count(*) FROM decks_cards WHERE id_card = :id")
                .param("id", deckCard).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void rejectsUnsupportedSortsAndInvertedRanges() throws Exception {
        mvc.perform(get("/api/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("sort", "sql"))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("sort", ""))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/users/me/collections")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("energyMin", "5")
                        .param("energyMax", "1"))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    private TestSession createUser() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        MvcResult result = mvc.perform(post("/api/auth/signin")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"CardApi-%s","email":"%s@example.invalid","password":"Test password 1"}
                                """.formatted(suffix, suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        // Collection assertions use explicitly configured ownership rather than the starter grant.
        jdbc.sql("DELETE FROM collections WHERE id_user = :id")
                .param("id", response.path("user").path("id").asInt()).update();
        return new TestSession(response.path("accessToken").asText(), response.path("user").path("id").asInt());
    }

    private void promoteToAdmin(TestSession user) {
        jdbc.sql("""
                UPDATE users
                SET id_role = (SELECT id FROM roles WHERE code = 'ADMIN')
                WHERE id = :userId
                """)
                .param("userId", user.userId())
                .update();
    }

    private static String bearer(TestSession session) {
        return "Bearer " + session.accessToken();
    }

    private record TestSession(String accessToken, int userId) {
    }
}
