package webapp.pvp;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import webapp.battle.BattleBudget;
import webapp.battle.BattleEngineClient;
import webapp.battle.BattleFailure;
import webapp.battle.EnginePvpBattleRequest;
import webapp.battle.EnginePvpBattleResponse;
import webapp.economy.ReservationTestStorage;

/** Database-backed tests for ranked PvP matchmaking queue, polling, cancellation, and history. */
@SpringBootTest(properties = {
        "app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"
})
class PvpQueueDatabaseTests {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcClient jdbc;
    @MockitoBean private BattleEngineClient engineClient;

    private MockMvc mvc;
    private TestUser playerA;
    private TestUser playerB;
    private int deckAId;
    private int deckBId;

    @BeforeEach
    void prepare() throws Exception {
        reset(engineClient);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        jdbc.sql("DELETE FROM pvp_matchmaking_queue").update();
        playerA = createUser("PvpA");
        playerB = createUser("PvpB");
        deckAId = createPlayableDeck(playerA.userId());
        deckBId = createPlayableDeck(playerB.userId());
    }

    @Test
    void matchesWaitingOpponentExecutesRankedBattleAndExposesHistoryToBothPlayers() throws Exception {
        when(engineClient.executePvp(any(EnginePvpBattleRequest.class), any(BattleBudget.class)))
                .thenReturn(new EnginePvpBattleResponse(
                        "RANKED",
                        "PLAYER_A_WIN",
                        Integer.toString(playerA.userId()),
                        playerA.nickname(),
                        List.of("Round 1: Player A strikes", "Player A wins")));

        MvcResult joinA = mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckAId + "}"))
                .andExpect(status().isAccepted())
                .andReturn();
        JsonNode joinABody = JSON.readTree(joinA.getResponse().getContentAsString());
        int ticketA = joinABody.get("ticketId").intValue();
        assertThat(joinABody.get("status").stringValue()).isEqualTo("WAITING");
        assertThat(joinABody.has("battle")).isFalse();
        verifyNoInteractions(engineClient);

        MvcResult pollAWaiting = mvc.perform(get("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(JSON.readTree(pollAWaiting.getResponse().getContentAsString()).get("status").stringValue())
                .isEqualTo("WAITING");

        // Same user cannot queue twice while already WAITING.
        mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckAId + "}"))
                .andExpect(status().isConflict());

        MvcResult joinB = mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckBId + "}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode joinBBody = JSON.readTree(joinB.getResponse().getContentAsString());
        int ticketB = joinBBody.get("ticketId").intValue();
        assertThat(ticketB).isNotEqualTo(ticketA);
        assertThat(joinBBody.get("status").stringValue()).isEqualTo("MATCHED");
        JsonNode battleB = joinBBody.get("battle");
        int battleId = battleB.get("id").intValue();
        assertThat(battleB.get("mode").stringValue()).isEqualTo("RANKED");
        assertThat(battleB.get("playerAId").intValue()).isEqualTo(playerA.userId());
        assertThat(battleB.get("playerBId").intValue()).isEqualTo(playerB.userId());
        assertThat(battleB.get("winnerId").intValue()).isEqualTo(playerA.userId());
        assertThat(battleB.get("outcome").stringValue()).isEqualTo("PLAYER_A_WIN");
        assertThat(battleB.get("rankingDelta").intValue()).isZero();
        assertThat(battleB.get("playerARankingDelta").intValue()).isEqualTo(350);
        assertThat(battleB.get("playerBRankingDelta").intValue()).isEqualTo(-100);
        assertThat(battleB.get("battleLog").size()).isEqualTo(2);
        assertThat(battleB.get("rewards").size()).isEqualTo(2);
        assertThat(battleB.get("rewards").get(0).get("userId").intValue()).isEqualTo(playerA.userId());
        assertThat(battleB.get("rewards").get(0).get("policyCode").stringValue()).isEqualTo("RANKED_PVP");
        assertThat(battleB.get("rewards").get(0).get("resourceType").stringValue()).isEqualTo("COBALT_SHARDS");
        assertThat(battleB.get("rewards").get(0).get("amount").intValue()).isEqualTo(35);
        assertThat(battleB.get("rewards").get(1).get("userId").intValue()).isEqualTo(playerB.userId());
        assertThat(battleB.get("rewards").get(1).get("amount").intValue()).isEqualTo(10);
        assertThat(cobaltShards(playerA.userId())).isEqualTo(535);
        assertThat(cobaltShards(playerB.userId())).isEqualTo(510);
        assertThat(rankingPoints(playerA.userId())).isEqualTo(1350);
        assertThat(rankingPoints(playerB.userId())).isEqualTo(900);

        ArgumentCaptor<EnginePvpBattleRequest> requestCaptor = ArgumentCaptor.forClass(EnginePvpBattleRequest.class);
        verify(engineClient, times(1)).executePvp(requestCaptor.capture(), any(BattleBudget.class));
        EnginePvpBattleRequest engineRequest = requestCaptor.getValue();
        assertThat(engineRequest.mode()).isEqualTo("RANKED");
        assertThat(engineRequest.playerA().userId()).isEqualTo(Integer.toString(playerA.userId()));
        assertThat(engineRequest.playerB().userId()).isEqualTo(Integer.toString(playerB.userId()));
        assertThat(engineRequest.deckA().entries()).hasSize(30);
        assertThat(engineRequest.deckB().entries()).hasSize(30);

        MvcResult pollAMatched = mvc.perform(get("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pollABody = JSON.readTree(pollAMatched.getResponse().getContentAsString());
        assertThat(pollABody.get("ticketId").intValue()).isEqualTo(ticketA);
        assertThat(pollABody.get("status").stringValue()).isEqualTo("MATCHED");
        assertThat(pollABody.get("battle").get("id").intValue()).isEqualTo(battleId);
        assertThat(pollABody.get("battle").get("rankingDelta").intValue()).isZero();
        assertThat(pollABody.get("battle").get("playerARankingDelta").intValue()).isEqualTo(350);
        assertThat(pollABody.get("battle").get("playerBRankingDelta").intValue()).isEqualTo(-100);

        for (TestUser player : List.of(playerA, playerB)) {
            MvcResult historyResult = mvc.perform(get("/api/battles/history?mode=RANKED")
                            .header("Authorization", bearer(player)))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode history = JSON.readTree(historyResult.getResponse().getContentAsString());
            assertThat(history.isArray()).isTrue();
            assertThat(history.size()).isEqualTo(1);
            assertThat(history.get(0).get("id").intValue()).isEqualTo(battleId);
            assertThat(history.get(0).get("mode").stringValue()).isEqualTo("RANKED");
            assertThat(history.get(0).get("rankingDelta").intValue()).isZero();
            assertThat(history.get(0).get("playerARankingDelta").intValue()).isEqualTo(350);
            assertThat(history.get(0).get("playerBRankingDelta").intValue()).isEqualTo(-100);
            assertThat(history.get(0).get("rewards").size()).isEqualTo(2);
        }
    }

    @Test
    void adminWinnerReceivesRankedRewardWithoutChangingF06Holds() throws Exception {
        jdbc.sql("UPDATE users SET id_role = (SELECT id FROM roles WHERE code = 'ADMIN') WHERE id = :user")
                .param("user", playerA.userId()).update();
        ReservationTestStorage.install(jdbc);
        int negotiationId = ReservationTestStorage.hold(
                jdbc, playerA.userId(), playerB.userId(), 24, OffsetDateTime.now().plusHours(1));
        try {
            when(engineClient.executePvp(any(EnginePvpBattleRequest.class), any(BattleBudget.class)))
                    .thenReturn(new EnginePvpBattleResponse(
                            "RANKED", "PLAYER_A_WIN", Integer.toString(playerA.userId()),
                            playerA.nickname(), List.of("Admin wins")));

            mvc.perform(post("/api/pvp/queue")
                            .header("Authorization", bearer(playerA))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"deckId\":" + deckAId + "}"))
                    .andExpect(status().isAccepted());
            MvcResult matched = mvc.perform(post("/api/pvp/queue")
                            .header("Authorization", bearer(playerB))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"deckId\":" + deckBId + "}"))
                    .andExpect(status().isOk())
                    .andReturn();

            JsonNode battle = JSON.readTree(matched.getResponse().getContentAsString()).get("battle");
            assertThat(battle.get("rewards").get(0).get("amount").intValue()).isEqualTo(35);
            assertThat(cobaltShards(playerA.userId())).isEqualTo(535);
            assertThat(jdbc.sql("""
                    SELECT token_amount FROM trade_token_reservations
                    WHERE negotiation_id = :negotiation AND id_user = :user
                    """).param("negotiation", negotiationId).param("user", playerA.userId())
                    .query(Long.class).single()).isEqualTo(24L);
            assertThat(jdbc.sql("""
                    SELECT count(*) FROM trade_token_reservations
                    WHERE negotiation_id = :negotiation
                    """).param("negotiation", negotiationId).query(Integer.class).single()).isEqualTo(1);
        } finally {
            int announcementId = jdbc.sql("DELETE FROM current_negotiations WHERE id = :id RETURNING announce_id")
                    .param("id", negotiationId).query(Integer.class).single();
            jdbc.sql("DELETE FROM original_announces WHERE id = :id").param("id", announcementId).update();
        }
    }

    @Test
    void cancelsWaitingTicketAndAllowsSubsequentRequeue() throws Exception {
        MvcResult joinA = mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckAId + "}"))
                .andExpect(status().isAccepted())
                .andReturn();
        int ticketA = JSON.readTree(joinA.getResponse().getContentAsString()).get("ticketId").intValue();

        MvcResult deleted = mvc.perform(delete("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(JSON.readTree(deleted.getResponse().getContentAsString()).get("status").stringValue())
                .isEqualTo("CANCELLED");

        MvcResult polled = mvc.perform(get("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(JSON.readTree(polled.getResponse().getContentAsString()).get("status").stringValue())
                .isEqualTo("CANCELLED");

        // Deleting a CANCELLED ticket again is rejected.
        mvc.perform(delete("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isConflict());

        // Player B does not match a cancelled ticket and enters as WAITING.
        mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckBId + "}"))
                .andExpect(status().isAccepted());
        verifyNoInteractions(engineClient);
    }

    @Test
    void deniesAccessToForeignTicketAndRejectsMissingTicket() throws Exception {
        MvcResult joinA = mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckAId + "}"))
                .andExpect(status().isAccepted())
                .andReturn();
        int ticketA = JSON.readTree(joinA.getResponse().getContentAsString()).get("ticketId").intValue();

        mvc.perform(get("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerB)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerB)))
                .andExpect(status().isForbidden());

        // Ticket remains WAITING for player A.
        MvcResult pollA = mvc.perform(get("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(JSON.readTree(pollA.getResponse().getContentAsString()).get("status").stringValue())
                .isEqualTo("WAITING");

        mvc.perform(get("/api/pvp/queue/99999999")
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/pvp/queue/99999999")
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isNotFound());
    }

    @Test
    void restoresOpponentToWaitingWhenEngineFails() throws Exception {
        MvcResult joinA = mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckAId + "}"))
                .andExpect(status().isAccepted())
                .andReturn();
        int ticketA = JSON.readTree(joinA.getResponse().getContentAsString()).get("ticketId").intValue();

        when(engineClient.executePvp(any(EnginePvpBattleRequest.class), any(BattleBudget.class)))
                .thenThrow(BattleFailure.unavailable());

        mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckBId + "}"))
                .andExpect(status().isServiceUnavailable());
        assertThat(jdbc.sql("""
                SELECT count(*) FROM battle_history
                WHERE player_a_id IN (:playerA, :playerB) OR player_b_id IN (:playerA, :playerB)
                """).param("playerA", playerA.userId()).param("playerB", playerB.userId())
                .query(Long.class).single()).isZero();
        assertThat(cobaltShards(playerA.userId())).isEqualTo(500);
        assertThat(cobaltShards(playerB.userId())).isEqualTo(500);
        assertThat(rankingPoints(playerA.userId())).isEqualTo(1000);
        assertThat(rankingPoints(playerB.userId())).isEqualTo(1000);

        MvcResult pollA = mvc.perform(get("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(JSON.readTree(pollA.getResponse().getContentAsString()).get("status").stringValue())
                .isEqualTo("WAITING");

        when(engineClient.executePvp(any(EnginePvpBattleRequest.class), any(BattleBudget.class)))
                .thenReturn(new EnginePvpBattleResponse(
                        "RANKED",
                        "DRAW",
                        null,
                        null,
                        List.of("Draw")));

        MvcResult retryB = mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckBId + "}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode retryBody = JSON.readTree(retryB.getResponse().getContentAsString());
        assertThat(retryBody.get("status").stringValue()).isEqualTo("MATCHED");
        assertThat(retryBody.get("battle").get("outcome").stringValue()).isEqualTo("DRAW");
        assertThat(retryBody.get("battle").get("winnerId").isNull()).isTrue();
        assertThat(retryBody.get("battle").get("rewards").get(0).get("amount").intValue()).isEqualTo(10);
        assertThat(retryBody.get("battle").get("rewards").get(1).get("amount").intValue()).isEqualTo(10);
        assertThat(retryBody.get("battle").get("rankingDelta").intValue()).isZero();
        assertThat(retryBody.get("battle").get("playerARankingDelta").intValue()).isZero();
        assertThat(retryBody.get("battle").get("playerBRankingDelta").intValue()).isZero();
        assertThat(cobaltShards(playerA.userId())).isEqualTo(510);
        assertThat(cobaltShards(playerB.userId())).isEqualTo(510);
        assertThat(rankingPoints(playerA.userId())).isEqualTo(1000);
        assertThat(rankingPoints(playerB.userId())).isEqualTo(1000);
    }

    @Test
    void floorsRankedLossAtZeroRecordsActualDeltasAndEnforcesNonNegativeConstraint() throws Exception {
        jdbc.sql("UPDATE users SET ranking_points = 40 WHERE id = :id").param("id", playerA.userId()).update();
        when(engineClient.executePvp(any(EnginePvpBattleRequest.class), any(BattleBudget.class)))
                .thenReturn(new EnginePvpBattleResponse(
                        "RANKED",
                        "PLAYER_B_WIN",
                        Integer.toString(playerB.userId()),
                        playerB.nickname(),
                        List.of("Player B wins")));

        mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckAId + "}"))
                .andExpect(status().isAccepted());
        MvcResult firstMatch = mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckBId + "}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode firstBattle = JSON.readTree(firstMatch.getResponse().getContentAsString()).get("battle");
        int firstBattleId = firstBattle.get("id").intValue();
        assertThat(firstBattle.get("rankingDelta").intValue()).isZero();
        assertThat(firstBattle.get("playerARankingDelta").intValue()).isEqualTo(-40);
        assertThat(firstBattle.get("playerBRankingDelta").intValue()).isEqualTo(350);
        assertThat(rankingPoints(playerA.userId())).isZero();
        assertThat(rankingPoints(playerB.userId())).isEqualTo(1350);
        assertThat(jdbc.sql("SELECT player_a_ranking_delta FROM battle_history WHERE id = :id")
                .param("id", firstBattleId).query(Integer.class).single()).isEqualTo(-40);
        assertThat(jdbc.sql("SELECT player_b_ranking_delta FROM battle_history WHERE id = :id")
                .param("id", firstBattleId).query(Integer.class).single()).isEqualTo(350);

        // Losing while already at 0 points keeps 0 points and records actualDelta = 0.
        mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckAId + "}"))
                .andExpect(status().isAccepted());
        MvcResult secondMatch = mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckBId + "}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode secondBattle = JSON.readTree(secondMatch.getResponse().getContentAsString()).get("battle");
        assertThat(secondBattle.get("rankingDelta").intValue()).isZero();
        assertThat(secondBattle.has("playerARankingDelta")).isTrue();
        assertThat(secondBattle.get("playerARankingDelta").intValue()).isZero();
        assertThat(secondBattle.get("playerBRankingDelta").intValue()).isEqualTo(350);
        assertThat(rankingPoints(playerA.userId())).isZero();
        assertThat(rankingPoints(playerB.userId())).isEqualTo(1700);

        // V19 CHECK constraint rejects negative ranking_points at database level.
        assertThatExceptionOfType(DataAccessException.class)
                .isThrownBy(() -> jdbc.sql("UPDATE users SET ranking_points = -1 WHERE id = :id")
                        .param("id", playerA.userId()).update())
                .satisfies(failure -> {
                    assertThat(failure.getMostSpecificCause()).isInstanceOf(SQLException.class)
                            .hasMessageContaining("users_ranking_points_check");
                    assertThat(((SQLException) failure.getMostSpecificCause()).getSQLState()).isEqualTo("23514");
                });
    }

    @Test
    void rollsBackRankingPointsAndShardsAtomicallyWhenRewardCreditFails() throws Exception {
        int startingShardsA = cobaltShards(playerA.userId());
        jdbc.sql("UPDATE users SET ranking_points = 500 WHERE id = :id").param("id", playerA.userId()).update();
        jdbc.sql("UPDATE users SET ranking_points = 700 WHERE id = :id").param("id", playerB.userId()).update();
        jdbc.sql("UPDATE inventory SET cobalt_shards = :max WHERE id_user = :id")
                .param("max", Integer.MAX_VALUE)
                .param("id", playerB.userId())
                .update();

        MvcResult joinA = mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckAId + "}"))
                .andExpect(status().isAccepted())
                .andReturn();
        int ticketA = JSON.readTree(joinA.getResponse().getContentAsString()).get("ticketId").intValue();

        when(engineClient.executePvp(any(EnginePvpBattleRequest.class), any(BattleBudget.class)))
                .thenReturn(new EnginePvpBattleResponse(
                        "RANKED",
                        "PLAYER_A_WIN",
                        Integer.toString(playerA.userId()),
                        playerA.nickname(),
                        List.of("Player A wins")));

        assertThatThrownBy(() -> mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckBId + "}")))
                .hasRootCauseInstanceOf(ArithmeticException.class);

        assertThat(rankingPoints(playerA.userId())).isEqualTo(500);
        assertThat(rankingPoints(playerB.userId())).isEqualTo(700);
        assertThat(cobaltShards(playerA.userId())).isEqualTo(startingShardsA);
        assertThat(cobaltShards(playerB.userId())).isEqualTo(Integer.MAX_VALUE);
        assertThat(jdbc.sql("""
                SELECT count(*) FROM battle_history
                WHERE player_a_id IN (:playerA, :playerB) OR player_b_id IN (:playerA, :playerB)
                """).param("playerA", playerA.userId()).param("playerB", playerB.userId())
                .query(Long.class).single()).isZero();
        assertThat(jdbc.sql("""
                SELECT count(*) FROM battle_rewards
                WHERE user_id IN (:playerA, :playerB)
                """).param("playerA", playerA.userId()).param("playerB", playerB.userId())
                .query(Long.class).single()).isZero();

        MvcResult pollA = mvc.perform(get("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(JSON.readTree(pollA.getResponse().getContentAsString()).get("status").stringValue())
                .isEqualTo("WAITING");
    }

    @Test
    void exposesMatchingTicketAsWaitingAndValidatesPayloads() throws Exception {
        MvcResult joinA = mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckAId + "}"))
                .andExpect(status().isAccepted())
                .andReturn();
        int ticketA = JSON.readTree(joinA.getResponse().getContentAsString()).get("ticketId").intValue();

        jdbc.sql("UPDATE pvp_matchmaking_queue SET status = 'MATCHING' WHERE id = :id")
                .param("id", ticketA)
                .update();

        MvcResult pollMatching = mvc.perform(get("/api/pvp/queue/" + ticketA)
                        .header("Authorization", bearer(playerA)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(JSON.readTree(pollMatching.getResponse().getContentAsString()).get("status").stringValue())
                .isEqualTo("WAITING");

        mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":0}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/pvp/queue")
                        .header("Authorization", bearer(playerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\":" + deckAId + "}"))
                .andExpect(status().isNotFound());
    }

    private TestUser createUser(String prefix) throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String nickname = prefix + "-" + suffix;
        MvcResult result = mvc.perform(post("/api/auth/signin")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"%s","email":"%s@example.invalid","password":"Test password 1"}
                                """.formatted(nickname, suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode body = JSON.readTree(result.getResponse().getContentAsString());
        return new TestUser(
                body.path("accessToken").stringValue(),
                body.path("user").path("id").intValue(),
                nickname);
    }

    private int createPlayableDeck(int userId) {
        int deckId = jdbc.sql("INSERT INTO decks(id_user) VALUES (:user) RETURNING id")
                .param("user", userId)
                .query(Integer.class)
                .single();
        List<Integer> cardIds = jdbc.sql("""
                INSERT INTO cards(name, id_type, id_faction, id_rarity, energy_cost, power, value_atk, value_def)
                SELECT 'PvP card ' || n,
                       (SELECT id FROM card_types WHERE code = CASE WHEN n <= 25 THEN 'CREATURE' ELSE 'EQUIPMENT' END),
                       (SELECT id FROM factions WHERE code = 'CYB'),
                       (SELECT id FROM rarities WHERE code = 'COMMON'), 1, 1, 3, 5
                FROM generate_series(1, 30) n RETURNING id
                """).query(Integer.class).list();
        for (int index = 0; index < cardIds.size(); index++) {
            int cardId = cardIds.get(index);
            int artId = jdbc.sql("INSERT INTO cards_arts(id_card, art_code) VALUES (:card, 'STANDARD') RETURNING id_art")
                    .param("card", cardId)
                    .query(Integer.class)
                    .single();
            jdbc.sql("""
                    INSERT INTO collections(id_user, id_card, id_card_art, owned_replica, tradable_replica)
                    VALUES (:user, :card, :art, 1, 1)
                    """)
                    .param("user", userId)
                    .param("card", cardId)
                    .param("art", artId)
                    .update();
            jdbc.sql("INSERT INTO decks_cards(id_deck, id_card, id_card_art, destination) VALUES (:deck, :card, :art, :dest)")
                    .param("deck", deckId)
                    .param("card", cardId)
                    .param("art", artId)
                    .param("dest", index < 25 ? "ROUND" + (index / 5 + 1) : "EQUIPMENT")
                    .update();
        }
        return deckId;
    }

    private static String bearer(TestUser user) {
        return "Bearer " + user.accessToken();
    }

    private int cobaltShards(int userId) {
        return jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :user")
                .param("user", userId)
                .query(Integer.class)
                .single();
    }

    private int rankingPoints(int userId) {
        return jdbc.sql("SELECT ranking_points FROM users WHERE id = :user")
                .param("user", userId)
                .query(Integer.class)
                .single();
    }

    private record TestUser(String accessToken, int userId, String nickname) {
    }
}
