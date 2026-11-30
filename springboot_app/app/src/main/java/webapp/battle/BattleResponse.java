package webapp.battle;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;

/** Public response deliberately omits the internal tutorial field. */
public record BattleResponse(String stageId, int stageNumber, String stageTitle,
        EngineBattleRequest.Challenger challenger, String enemyName, String outcome,
        String winner, List<String> battleLog,
        @JsonInclude(JsonInclude.Include.NON_NULL) Long shardsAwarded) {
    public BattleResponse { battleLog = List.copyOf(battleLog); }

    public BattleResponse(String stageId, int stageNumber, String stageTitle,
            EngineBattleRequest.Challenger challenger, String enemyName, String outcome,
            String winner, List<String> battleLog) {
        this(stageId, stageNumber, stageTitle, challenger, enemyName, outcome, winner, battleLog, null);
    }

    public BattleResponse withShardsAwarded(long amount) {
        return new BattleResponse(stageId, stageNumber, stageTitle, challenger, enemyName, outcome,
                winner, battleLog, amount);
    }
}
