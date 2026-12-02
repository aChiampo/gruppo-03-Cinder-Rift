package webapp.pvp;

import java.time.Instant;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.JsonNode;
import webapp.reward.BattleRewardView;

/** Public representation of one persisted battle history record. */
public record BattleHistoryEntry(
        int id,
        String mode,
        int playerAId,
        Integer playerBId,
        Integer winnerId,
        String outcome,
        JsonNode deckASnapshot,
        JsonNode deckBSnapshot,
        List<String> battleLog,
        int rankingDelta,
        Instant createdAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<BattleRewardView> rewards,
        @JsonInclude(JsonInclude.Include.NON_NULL) Integer playerARankingDelta,
        @JsonInclude(JsonInclude.Include.NON_NULL) Integer playerBRankingDelta) {
    public BattleHistoryEntry {
        battleLog = battleLog == null ? List.of() : List.copyOf(battleLog);
        rewards = rewards == null ? null : List.copyOf(rewards);
    }

    public BattleHistoryEntry(
            int id,
            String mode,
            int playerAId,
            Integer playerBId,
            Integer winnerId,
            String outcome,
            JsonNode deckASnapshot,
            JsonNode deckBSnapshot,
            List<String> battleLog,
            int rankingDelta,
            Instant createdAt) {
        this(id, mode, playerAId, playerBId, winnerId, outcome, deckASnapshot, deckBSnapshot,
                battleLog, rankingDelta, createdAt, null, null, null);
    }

    public BattleHistoryEntry(
            int id,
            String mode,
            int playerAId,
            Integer playerBId,
            Integer winnerId,
            String outcome,
            JsonNode deckASnapshot,
            JsonNode deckBSnapshot,
            List<String> battleLog,
            int rankingDelta,
            Instant createdAt,
            List<BattleRewardView> rewards) {
        this(id, mode, playerAId, playerBId, winnerId, outcome, deckASnapshot, deckBSnapshot,
                battleLog, rankingDelta, createdAt, rewards, null, null);
    }

    public BattleHistoryEntry withRewards(List<BattleRewardView> newRewards) {
        return new BattleHistoryEntry(id, mode, playerAId, playerBId, winnerId, outcome,
                deckASnapshot, deckBSnapshot, battleLog, rankingDelta, createdAt, newRewards,
                playerARankingDelta, playerBRankingDelta);
    }
}
