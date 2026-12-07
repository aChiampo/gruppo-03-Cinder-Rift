package webapp.auth;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.context.WebApplicationContext;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import webapp.battle.BattleBudget;
import webapp.battle.BattleBudgetFilter;
import webapp.battle.BattleFailure;
import webapp.battle.BattleSnapshotService;
import webapp.battle.PostgresBattleGuard;
import webapp.deck.CardCatalogRepository;
import webapp.deck.CardDefinition;
import webapp.deck.DeckRepository;
import webapp.deck.DeckValidator;

/** Real F01 JWTs, F05 data, PostgreSQL guards and transactions, and an observable HTTP engine double. */
@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
class BattleFlowDatabaseTests {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final AtomicInteger CALLS = new AtomicInteger();
    private static final AtomicReference<JsonNode> SNAPSHOT = new AtomicReference<>();
    private static volatile CountDownLatch entered;
    private static volatile CountDownLatch release;
    private static volatile boolean block;
    private static volatile int engineStatus;
    private static volatile String engineBody;
    private static volatile String engineOutcome;
    private static final ExecutorService HTTP_WORKERS = Executors.newVirtualThreadPerTaskExecutor();
    private static final HttpServer ENGINE = startEngine();

    @Autowired private WebApplicationContext context;
    @Autowired private AuthenticationService authentication;
    @Autowired private JdbcClient jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private PostgresBattleGuard guards;
    @Autowired private BattleSnapshotService snapshots;
    @Autowired private DeckRepository decks;
    @Autowired private DeckValidator validator;
    @Autowired private PlatformTransactionManager transactions;
    private MockMvc mvc;
    private AuthenticationService.IssuedSession owner;
    private int deckId;
    private List<Integer> cardIds;

    @DynamicPropertySource
    static void engineUrl(DynamicPropertyRegistry registry) {
        registry.add("app.battle.engine-url", () -> "http://127.0.0.1:" + ENGINE.getAddress().getPort());
    }

    private static HttpServer startEngine() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(HTTP_WORKERS);
            server.createContext("/api/battle/pve/", exchange -> {
                try {
                    JsonNode request = JSON.readTree(exchange.getRequestBody().readAllBytes());
                    SNAPSHOT.set(request);
                    CALLS.incrementAndGet();
                    entered.countDown();
                    if (block) release.await(15, TimeUnit.SECONDS);
                    ObjectNode result = JSON.createObjectNode();
                    result.put("stageId", "stage_01").put("stageNumber", 1).put("stageTitle", "Tutorial: title")
                            .put("enemyName", "Bot").put("outcome", engineOutcome)
                            .put("winner", switch (engineOutcome) {
                                case "VICTORY" -> request.get("challenger").get("displayName").stringValue();
                                case "DEFEAT" -> "Bot";
                                case "DRAW" -> "NONE";
                                default -> throw new IllegalStateException("Unexpected test outcome");
                            });
                    result.set("challenger", request.get("challenger"));
                    result.putArray("tutorialHints").add("hint");
                    result.putArray("battleLog").add("hint").add("  combat\nline  ").add("[EFFECT] event").add("hint");
                    byte[] body = (engineBody == null ? JSON.writeValueAsString(result) : engineBody)
                            .getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", engineStatus == 200
                            ? "application/json" : "application/problem+json");
                    exchange.sendResponseHeaders(engineStatus, body.length);
                    exchange.getResponseBody().write(body);
                } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                finally { exchange.close(); }
            });
            server.start();
            return server;
        } catch (Exception failure) { throw new IllegalStateException(failure); }
    }

    @BeforeEach
    void prepare() {
        entered = new CountDownLatch(1);
        release = new CountDownLatch(1);
        block = false;
        engineStatus = 200;
        engineBody = null;
        engineOutcome = "VICTORY";
        CALLS.set(0);
        SNAPSHOT.set(null);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity())
                .addFilters(context.getBean(BattleBudgetFilter.class)).build();
        String suffix = UUID.randomUUID().toString();
        owner = authentication.register("Battle-" + suffix, suffix + "@example.invalid", "Test password 1");
        deckId = jdbc.sql("INSERT INTO decks(id_user) VALUES (:user) RETURNING id")
                .param("user", owner.user().id()).query(Integer.class).single();
        // Isolated fixtures remain valid regardless of pending editorial seed repairs.
        cardIds = jdbc.sql("""
                INSERT INTO cards(name, id_type, id_faction, id_rarity, energy_cost, power, value_atk, value_def)
                SELECT 'F07 card ' || n,
                       (SELECT id FROM card_types WHERE code = CASE WHEN n <= 25 THEN 'CREATURE' ELSE 'EQUIPMENT' END),
                       (SELECT id FROM factions WHERE code = 'CYB'),
                       (SELECT id FROM rarities WHERE code = 'COMMON'), 1, 1, 3, 5
                FROM generate_series(1, 30) n RETURNING id
                """).query(Integer.class).list();
        for (int index = 0; index < cardIds.size(); index++) {
            int card = cardIds.get(index);
            int art = jdbc.sql("INSERT INTO cards_arts(id_card, art_code) VALUES (:card, 'STANDARD') RETURNING id_art")
                    .param("card", card).query(Integer.class).single();
            jdbc.sql("""
                    INSERT INTO collections(id_user, id_card, id_card_art, owned_replica, tradable_replica)
                    VALUES (:user, :card, :art, 1, 1)
                    """).param("user", owner.user().id()).param("card", card).param("art", art).update();
            jdbc.sql("INSERT INTO decks_cards(id_deck,id_card,id_card_art,destination) VALUES (:deck,:card,:art,:dest)")
                    .param("deck", deckId).param("card", card).param("art", art)
                    .param("dest", index < 25 ? "ROUND" + (index / 5 + 1) : "EQUIPMENT").update();
        }
        jdbc.sql("""
                INSERT INTO card_effects(card_id, effect_id, parameters, execution_order)
                VALUES (:card, (SELECT id FROM effects WHERE code='ATTACK_BONUS'), '{"amount":2}', 2),
                       (:card, (SELECT id FROM effects WHERE code='STARTING_DEFENSE_MODIFIER'), '{"amount":1}', 1)
                """).param("card", cardIds.getFirst()).update();
    }

    @AfterEach void unblockEngine() { release.countDown(); }
    @AfterAll static void stopEngine() { ENGINE.stop(0); HTTP_WORKERS.shutdownNow(); }

    private MvcResult send(String body) throws Exception {
        return mvc.perform(post("/api/battle/pve/stage_01").header("Authorization", "Bearer " + owner.accessToken())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    }

    @ParameterizedTest
    @CsvSource({"CR02,Induction Sight", "CR02,Containment Shell", "CR03,Arc Knuckles",
            "CR03,Parity Coupler", "CR03,Lastlight Bracers"})
    void seededEquipmentSurvivesDatabaseSnapshotAndHttpSerialization(String expansion, String name) throws Exception {
        var seeded = jdbc.sql("""
                SELECT c.id, a.id_art FROM cards c JOIN expansions e ON e.id = c.id_expansion
                JOIN cards_arts a ON a.id_card = c.id AND a.art_code = 'STANDARD'
                WHERE e.code = :expansion AND c.name = :name
                """).param("expansion", expansion).param("name", name)
                .query((row, index) -> List.of(row.getInt("id"), row.getInt("id_art"))).single();
        int card = seeded.get(0);
        jdbc.sql("""
                INSERT INTO collections(id_user,id_card,id_card_art,owned_replica,tradable_replica)
                VALUES (:user,:card,:art,1,1)
                ON CONFLICT (id_user,id_card,id_card_art) DO UPDATE SET owned_replica = collections.owned_replica + 1
                """).param("user", owner.user().id()).param("card", card).param("art", seeded.get(1)).update();
        jdbc.sql("UPDATE decks_cards SET id_card=:card,id_card_art=:art WHERE id_deck=:deck AND id_card=:old")
                .param("card", card).param("art", seeded.get(1)).param("deck", deckId).param("old", cardIds.get(25)).update();
        assertThat(finish(send()).getResponse().getStatus()).isEqualTo(200);
        var expected = JSON.createArrayNode();
        jdbc.sql("""
                SELECT e.id, e.code, ce.parameters::text AS parameters FROM card_effects ce
                JOIN effects e ON e.id = ce.effect_id WHERE ce.card_id = :card ORDER BY ce.execution_order
                """).param("card", card).query((row, index) -> {
                    var entry = expected.addObject();
                    entry.put("effectId", row.getInt("id")).put("code", row.getString("code"));
                    entry.set("parameters", JSON.readTree(row.getString("parameters")));
                    return row.getInt("id");
                }).list();
        JsonNode payload = SNAPSHOT.get();
        JsonNode equipment = null;
        for (JsonNode entry : payload.get("deck").get("entries")) {
            if (entry.get("cardId").intValue() == card) equipment = entry;
        }
        assertThat(equipment).isNotNull();
        assertThat(expected.size()).isEqualTo(name.equals("Containment Shell") ? 3 : 1);
        assertThat(equipment.get("effects")).isEqualTo(expected);
        // Optional export connects this real backend snapshot to the separate engine verification harness.
        String export = System.getProperty("equipment.snapshot.directory");
        if (export != null) {
            var directory = java.nio.file.Path.of(export);
            java.nio.file.Files.createDirectories(directory);
            java.nio.file.Files.writeString(directory.resolve(name.replace(' ', '_') + ".json"), JSON.writeValueAsString(payload));
        }
    }

    private MvcResult send() throws Exception { return send("{\"deckId\":" + deckId + "}"); }

    private MvcResult finish(MvcResult pending) throws Exception {
        pending.getAsyncResult(11000);
        return mvc.perform(asyncDispatch(pending)).andReturn();
    }

    @ParameterizedTest
    @ValueSource(strings = {"USER", "ADMIN"})
    void completesBattleWithTrustedProfileOrderedEffectsAndCleanLog(String role) throws Exception {
        jdbc.sql("UPDATE users SET id_role=(SELECT id FROM roles WHERE code=:role) WHERE id=:user")
                .param("role", role).param("user", owner.user().id()).update();
        MvcResult response = finish(send());
        assertThat(response.getResponse().getStatus()).isEqualTo(200);
        JsonNode result = JSON.readTree(response.getResponse().getContentAsString());
        assertThat(result.get("shardsAwarded").intValue()).isEqualTo(35);
        assertThat(result.has("tutorialHints")).isFalse();
        assertThat(result.get("battleLog").get(0).stringValue()).isEqualTo("  combat\nline  ");
        assertThat(result.get("battleLog").get(2).stringValue()).isEqualTo("hint");
        assertThat(CALLS.get()).isEqualTo(1);
        JsonNode payload = SNAPSHOT.get();
        assertThat(payload.get("challenger").get("userId").stringValue()).isEqualTo(Integer.toString(owner.user().id()));
        JsonNode entries = payload.get("deck").get("entries");
        assertThat(entries.size()).isEqualTo(30);
        assertThat(entries.get(0).get("cardId").isIntegralNumber()).isTrue();
        assertThat(entries.get(0).get("faction").stringValue()).isEqualTo("CYBORG");
        assertThat(entries.get(0).get("effects").get(0).get("code").stringValue()).isEqualTo("STARTING_DEFENSE_MODIFIER");
        int historyId = jdbc.sql("""
                SELECT id FROM battle_history WHERE mode = 'PVE' AND player_a_id = :user ORDER BY id DESC LIMIT 1
                """).param("user", owner.user().id()).query(Integer.class).single();
        assertThat(jdbc.sql("SELECT ranking_delta FROM battle_history WHERE id = :id")
                .param("id", historyId).query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("SELECT player_a_ranking_delta FROM battle_history WHERE id = :id")
                .param("id", historyId).query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("SELECT player_b_ranking_delta FROM battle_history WHERE id = :id")
                .param("id", historyId).query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("SELECT ranking_points FROM users WHERE id = :user")
                .param("user", owner.user().id()).query(Integer.class).single()).isEqualTo(1000);
        assertThat(jdbc.sql("SELECT count(*) FROM battle_rewards WHERE battle_history_id = :id")
                .param("id", historyId).query(Long.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :user")
                .param("user", owner.user().id()).query(Integer.class).single()).isEqualTo(535);
        JsonNode history = JSON.readTree(mvc.perform(get("/api/battles/history?mode=PVE")
                        .header("Authorization", "Bearer " + owner.accessToken()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(history.get(0).get("rewards").get(0).get("amount").intValue()).isEqualTo(35);
        assertThat(history.get(0).get("rankingDelta").intValue()).isZero();
        assertThat(history.get(0).has("playerARankingDelta")).isFalse();
        assertThat(history.get(0).has("playerBRankingDelta")).isFalse();
        try (var next = guards.acquire(owner.user().id(), BattleBudget.start(Clock.systemUTC()))) { assertThat(next).isNotNull(); }
    }

    @Test
    void everyCompletedPveRequestPersistsAndCreditsASeparateBattle() throws Exception {
        JsonNode first = JSON.readTree(finish(send()).getResponse().getContentAsString());
        JsonNode second = JSON.readTree(finish(send()).getResponse().getContentAsString());
        assertThat(first.get("shardsAwarded").intValue()).isEqualTo(35);
        assertThat(second.get("shardsAwarded").intValue()).isEqualTo(35);
        assertThat(jdbc.sql("""
                SELECT count(*) FROM battle_history WHERE mode = 'PVE' AND player_a_id = :user
                """).param("user", owner.user().id()).query(Long.class).single()).isEqualTo(2);
        assertThat(jdbc.sql("""
                SELECT count(*) FROM battle_rewards r JOIN battle_history h ON h.id = r.battle_history_id
                WHERE h.mode = 'PVE' AND h.player_a_id = :user
                """).param("user", owner.user().id()).query(Long.class).single()).isEqualTo(2);
        assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :user")
                .param("user", owner.user().id()).query(Integer.class).single()).isEqualTo(570);
    }

    @ParameterizedTest
    @CsvSource({"DEFEAT,10", "DRAW,10"})
    void awardsPveLossesAndDraws(String outcome, int expectedAmount) throws Exception {
        int startingBalance = jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :user")
                .param("user", owner.user().id()).query(Integer.class).single();
        engineOutcome = outcome;
        JsonNode result = JSON.readTree(finish(send()).getResponse().getContentAsString());
        assertThat(result.get("outcome").stringValue()).isEqualTo(outcome);
        assertThat(result.get("shardsAwarded").intValue()).isEqualTo(expectedAmount);
        assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :user")
                .param("user", owner.user().id()).query(Integer.class).single()).isEqualTo(startingBalance + expectedAmount);
        assertThat(jdbc.sql("SELECT ranking_points FROM users WHERE id = :user")
                .param("user", owner.user().id()).query(Integer.class).single()).isEqualTo(1000);
        assertThat(jdbc.sql("SELECT outcome FROM battle_history WHERE mode = 'PVE' AND player_a_id = :user")
                .param("user", owner.user().id()).query(String.class).single()).isEqualTo(outcome);
        Integer winnerId = jdbc.sql("""
                SELECT winner_id FROM battle_history WHERE mode = 'PVE' AND player_a_id = :user
                """).param("user", owner.user().id()).query(Integer.class).optional().orElse(null);
        if ("VICTORY".equals(outcome)) assertThat(winnerId).isEqualTo(owner.user().id());
        else assertThat(winnerId).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "{}", "[]", "{\"deckId\":null}", "{\"deckId\":\"1\"}",
            "{\"deckId\":1.0}", "{\"deckId\":2147483648}", "{\"deckId\":0}", "{\"deckId\":-1}",
            "{\"deckId\":1,\"userId\":1}", "{\"deckId\":true}", "{"})
    void rejectsInvalidPublicBodiesBeforeCallingTheEngine(String body) throws Exception {
        assertThat(send(body).getResponse().getStatus()).isEqualTo(400);
        assertThat(CALLS.get()).isZero();
    }

    @Test
    void rejectsMissingBodiesUnsupportedTypesAndInvalidOrRevokedTokens() throws Exception {
        mvc.perform(post("/api/battle/pve/stage_01").header("Authorization", "Bearer " + owner.accessToken())
                .contentType(MediaType.APPLICATION_JSON)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/battle/pve/stage_01").header("Authorization", "Bearer " + owner.accessToken())
                .contentType(MediaType.TEXT_PLAIN).content("{}")).andExpect(status().isUnsupportedMediaType());
        mvc.perform(post("/api/battle/pve/stage_01").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/battle/pve/stage_01").header("Authorization", "Bearer invalid")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        jdbc.sql("UPDATE refresh_tokens SET revoked_at=now() WHERE id_user=:user").param("user", owner.user().id()).update();
        assertThat(send().getResponse().getStatus()).isEqualTo(401);
        assertThat(CALLS.get()).isZero();
    }

    @Test
    void makesMissingAndForeignDecksIndistinguishableAndReleasesGuardAfterValidation() throws Exception {
        int ownDeck = deckId;
        String suffix = UUID.randomUUID().toString();
        int other = authentication.register("Other-" + suffix, suffix + "@example.invalid", "Test password 1").user().id();
        int foreign = jdbc.sql("INSERT INTO decks(id_user) VALUES (:user) RETURNING id")
                .param("user", other).query(Integer.class).single();
        deckId = foreign;
        String foreignResponse = finish(send()).getResponse().getContentAsString();
        deckId = Integer.MAX_VALUE;
        assertThat(finish(send()).getResponse().getContentAsString()).isEqualTo(foreignResponse);
        assertThat(JSON.readTree(foreignResponse).get("status").intValue()).isEqualTo(404);
        deckId = ownDeck;
        jdbc.sql("DELETE FROM decks_cards WHERE id_deck=:deck AND id_card=:card")
                .param("deck", deckId).param("card", cardIds.getFirst()).update();
        MvcResult invalid = finish(send());
        assertThat(invalid.getResponse().getStatus()).isEqualTo(422);
        assertThat(JSON.readTree(invalid.getResponse().getContentAsString()).get("violations").isArray()).isTrue();
        assertThat(CALLS.get()).isZero();
        try (var next = guards.acquire(owner.user().id(), BattleBudget.start(Clock.systemUTC()))) { assertThat(next).isNotNull(); }
    }

    @Test
    void rejectsSameUserAcrossGuardInstancesAndDoesNotHoldDataLocksDuringRemoteWork() throws Exception {
        block = true;
        MvcResult first = send();
        assertThat(entered.await(4, TimeUnit.SECONDS)).isTrue();
        MvcResult second = finish(send());
        assertThat(second.getResponse().getStatus()).isEqualTo(409);
        assertThat(JSON.readTree(second.getResponse().getContentAsString()).get("code").stringValue())
                .isEqualTo("BATTLE_IN_PROGRESS");
        PostgresBattleGuard anotherInstance = new PostgresBattleGuard(dataSource);
        assertThatThrownBy(() -> anotherInstance.acquire(owner.user().id(), BattleBudget.start(Clock.systemUTC())))
                .isInstanceOf(BattleFailure.class);
        try (var independent = anotherInstance.acquire(Integer.MAX_VALUE, BattleBudget.start(Clock.systemUTC()))) {
            assertThat(independent).isNotNull();
        }
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var statement = connection.createStatement()) {
                try (var rows = statement.executeQuery("SELECT pg_try_advisory_xact_lock(1806, 0)")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getBoolean(1)).isTrue();
                }
                statement.executeQuery("SELECT id FROM users WHERE id=" + owner.user().id() + " FOR UPDATE NOWAIT").close();
                statement.executeQuery("SELECT id FROM decks WHERE id=" + deckId + " FOR UPDATE NOWAIT").close();
            }
            connection.rollback();
        }
        release.countDown();
        assertThat(finish(first).getResponse().getStatus()).isEqualTo(200);
        assertThat(CALLS.get()).isEqualTo(1);
        var old = guards.acquire(owner.user().id(), BattleBudget.start(Clock.systemUTC()));
        old.close();
        try (var fresh = anotherInstance.acquire(owner.user().id(), BattleBudget.start(Clock.systemUTC()))) {
            old.close();
            assertThatThrownBy(() -> guards.acquire(owner.user().id(), BattleBudget.start(Clock.systemUTC())))
                    .isInstanceOf(BattleFailure.class);
        }
    }

    @Test
    void releasesGuardAtHttpTimeoutEvenWhileRemoteWorkRemainsUncertain() throws Exception {
        block = true;
        long started = System.nanoTime();
        MvcResult pending = send();
        assertThat(entered.await(4, TimeUnit.SECONDS)).isTrue();
        MvcResult result = finish(pending);
        assertThat(result.getResponse().getStatus()).isEqualTo(504);
        assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)).isLessThan(10000);
        try (var next = guards.acquire(owner.user().id(), BattleBudget.start(Clock.systemUTC()))) { assertThat(next).isNotNull(); }
        assertThat(jdbc.sql("SELECT count(*) FROM battle_history WHERE mode = 'PVE' AND player_a_id = :user")
                .param("user", owner.user().id()).query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :user")
                .param("user", owner.user().id()).query(Integer.class).single()).isEqualTo(500);
        assertThat(CALLS.get()).isEqualTo(1);
    }

    @Test
    void snapshotsAreImmutableAfterPreparationAndIgnoreChallengeability() {
        var payload = snapshots.prepare(owner.user(), deckId, BattleBudget.start(Clock.systemUTC()));
        jdbc.sql("UPDATE cards SET value_atk=99 WHERE id=:card").param("card", cardIds.getFirst()).update();
        assertThat(payload.deck().entries().getFirst().baseAtk()).isEqualTo(3);
        assertThat(jdbc.sql("SELECT is_challengeable FROM decks WHERE id=:deck")
                .param("deck", deckId).query(Boolean.class).single()).isFalse();
    }

    @Test
    void translatesEngineErrorsAndReleasesGuardWithoutExposingInternalDetails() throws Exception {
        engineStatus = 422;
        engineBody = "{\"status\":422,\"violations\":[\"private snapshot error\"]}";
        MvcResult failure = finish(send());
        assertThat(failure.getResponse().getStatus()).isEqualTo(502);
        assertThat(failure.getResponse().getContentAsString()).doesNotContain("private");
        engineStatus = 404;
        engineBody = "{\"status\":404,\"stageId\":\"missing\"}";
        MvcResult missing = finish(send());
        assertThat(missing.getResponse().getStatus()).isEqualTo(404);
        assertThat(JSON.readTree(missing.getResponse().getContentAsString()).get("stageId").stringValue()).isEqualTo("missing");
        engineStatus = 409;
        engineBody = "{\"status\":409,\"eventCode\":\"BLOOD_MOON\"}";
        MvcResult inactive = finish(send());
        assertThat(inactive.getResponse().getStatus()).isEqualTo(409);
        assertThat(JSON.readTree(inactive.getResponse().getContentAsString()).get("eventCode").stringValue())
                .isEqualTo("BLOOD_MOON");
        assertThat(jdbc.sql("SELECT count(*) FROM battle_history WHERE mode = 'PVE' AND player_a_id = :user")
                .param("user", owner.user().id()).query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :user")
                .param("user", owner.user().id()).query(Integer.class).single()).isEqualTo(500);
    }

    @ParameterizedTest
    @ValueSource(strings = {"catalog", "user", "deck"})
    void snapshotConflictsReturn503AndReleaseTheBattleGuard(String resource) throws Exception {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            String sql = switch (resource) {
                case "catalog" -> "SELECT pg_advisory_xact_lock(1806, 0)";
                case "user" -> "SELECT id FROM users WHERE id = " + owner.user().id() + " FOR UPDATE";
                default -> "SELECT id FROM decks WHERE id = " + deckId + " FOR UPDATE";
            };
            try (var statement = connection.createStatement()) { statement.executeQuery(sql).close(); }
            var result = finish(send());
            assertThat(result.getResponse().getStatus()).isEqualTo(503);
            assertThat(JSON.readTree(result.getResponse().getContentAsString()).path("code").asText())
                    .isEqualTo("TEMPORARILY_UNAVAILABLE");
            assertThat(CALLS.get()).isZero();
            try (var next = guards.acquire(owner.user().id(), BattleBudget.start(Clock.systemUTC()))) {
                assertThat(next).isNotNull();
            }
            connection.rollback();
        }
        assertThat(finish(send()).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void reservedCopiesRemainPlayableInTheSnapshot() {
        int other = authentication.register("Hold-" + UUID.randomUUID(), UUID.randomUUID() + "@example.invalid", "test password").user().id();
        int n = webapp.economy.ReservationTestStorage.hold(jdbc, owner.user().id(), other, 0,
                java.time.OffsetDateTime.now().plusHours(1));
        jdbc.sql("DELETE FROM trade_token_reservations WHERE negotiation_id = :id").param("id", n).update();
        var entry = decks.findEntries(owner.user().id(), deckId).getFirst();
        jdbc.sql("UPDATE collections SET tradable_replica = 1 WHERE id_user = :user AND id_card = :card AND id_card_art = :art")
                .param("user", owner.user().id()).param("card", entry.cardId()).param("art", entry.cardArtId()).update();
        String offer = "[{\"cardId\":" + entry.cardId() + ",\"cardArtId\":" + entry.cardArtId() + ",\"quantity\":1}]";
        jdbc.sql("UPDATE current_negotiations SET current_p_cards_offer = CAST(:offer AS jsonb) WHERE id = :n")
                .param("offer", offer).param("n", n).update();
        jdbc.sql("INSERT INTO trade_card_reservations (negotiation_id, id_user, id_card, id_card_art, offer_version, quantity, expires_at) SELECT :n, :user, :card, :art, 1, 1, a.expires_at FROM original_announces a JOIN current_negotiations n ON n.announce_id = a.id WHERE n.id = :n")
                .param("n", n).param("user", owner.user().id()).param("card", entry.cardId()).param("art", entry.cardArtId()).update();
        try {
            var payload = snapshots.prepare(owner.user(), deckId, BattleBudget.start(Clock.systemUTC()));
            assertThat(payload.deck().entries()).isNotEmpty();
        } finally {
            int announce = jdbc.sql("DELETE FROM current_negotiations WHERE id = :n RETURNING announce_id").param("n", n).query(Integer.class).single();
            jdbc.sql("DELETE FROM original_announces WHERE id = :id").param("id", announce).update();
        }
    }

    @Test
    void validationAndStatsShareOneDatabaseViewDespiteAConcurrentCatalogCommit() {
        CardCatalogRepository concurrentCatalog = new CardCatalogRepository(jdbc) {
            @Override
            public java.util.Map<Integer, CardDefinition> findCards(java.util.Set<Integer> ids) {
                var metadata = super.findCards(ids);
                assertThat(jdbc.sql("SHOW transaction_isolation").query(String.class).single()).isEqualTo("repeatable read");
                java.util.concurrent.CompletableFuture.runAsync(() ->
                        jdbc.sql("UPDATE cards SET power=9, value_atk=99 WHERE id=:card")
                                .param("card", cardIds.getFirst()).update()).join();
                return metadata;
            }
        };
        var service = new BattleSnapshotService(transactions, decks, concurrentCatalog, validator, jdbc, JSON);
        var payload = service.prepare(owner.user(), deckId, BattleBudget.start(Clock.systemUTC()));
        assertThat(payload.deck().entries().getFirst().powerPoints()).isEqualTo(1);
        assertThat(payload.deck().entries().getFirst().baseAtk()).isEqualTo(3);
        assertThat(jdbc.sql("SELECT value_atk FROM cards WHERE id=:card")
                .param("card", cardIds.getFirst()).query(Integer.class).single()).isEqualTo(99);
    }

    @Test
    void migratedInitialCollectionCanProduceACompletePlayableBattleSnapshot() throws Exception {
        var rows = jdbc.sql("""
                SELECT c.id, a.id_art, t.code AS type
                FROM cards c JOIN cards_arts a ON a.id_card=c.id
                JOIN card_types t ON t.id=c.id_type
                JOIN expansions e ON e.id=c.id_expansion
                WHERE e.code='CR01' AND a.art_code='STANDARD' ORDER BY c.energy_cost, c.id
                """).query((row, index) -> new Object[]{row.getInt("id"), row.getInt("id_art"),
                        row.getString("type")}).list();
        assertThat(rows).hasSize(30);
        jdbc.sql("DELETE FROM decks_cards WHERE id_deck=:deck").param("deck", deckId).update();
        int creature = 0;
        for (Object[] row : rows) {
            String destination = "EQUIPMENT".equals(row[2]) ? "EQUIPMENT" : "ROUND" + (creature++ / 5 + 1);
            jdbc.sql("""
                    INSERT INTO collections(id_user,id_card,id_card_art,owned_replica,tradable_replica)
                    VALUES (:user,:card,:art,1,1)
                    ON CONFLICT (id_user, id_card, id_card_art) DO NOTHING
                    """).param("user", owner.user().id()).param("card", row[0]).param("art", row[1]).update();
            jdbc.sql("INSERT INTO decks_cards(id_deck,id_card,id_card_art,destination) VALUES (:deck,:card,:art,:dest)")
                    .param("deck", deckId).param("card", row[0]).param("art", row[1]).param("dest", destination).update();
        }
        MvcResult result = finish(send());
        assertThat(result.getResponse().getStatus()).as(result.getResponse().getContentAsString()).isEqualTo(200);
        assertThat(SNAPSHOT.get().get("deck").get("entries").size()).isEqualTo(30);
    }
}
