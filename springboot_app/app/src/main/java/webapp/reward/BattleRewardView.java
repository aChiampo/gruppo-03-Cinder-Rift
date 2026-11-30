package webapp.reward;

import java.util.Objects;

public record BattleRewardView(
        int userId,
        String policyCode,
        BattleRewardResource resourceType,
        int amount) {
    public BattleRewardView {
        if (userId <= 0) throw new IllegalArgumentException("User ID must be positive");
        Objects.requireNonNull(policyCode, "policyCode");
        Objects.requireNonNull(resourceType, "resourceType");
        if (amount <= 0) throw new IllegalArgumentException("A reward amount must be positive");
    }
}
