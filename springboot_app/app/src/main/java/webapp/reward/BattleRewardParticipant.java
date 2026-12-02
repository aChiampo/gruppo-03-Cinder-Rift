package webapp.reward;

import java.util.Objects;

public record BattleRewardParticipant(int userId, BattleRewardOutcome outcome) {
    public BattleRewardParticipant {
        if (userId <= 0) throw new IllegalArgumentException("User ID must be positive");
        Objects.requireNonNull(outcome, "outcome");
    }
}
