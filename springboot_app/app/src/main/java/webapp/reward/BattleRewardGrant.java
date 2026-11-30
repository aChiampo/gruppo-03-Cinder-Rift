package webapp.reward;

import java.util.Objects;

public record BattleRewardGrant(int userId, BattleRewardResource resourceType, long amount) {
    public BattleRewardGrant {
        if (userId <= 0) throw new IllegalArgumentException("User ID must be positive");
        Objects.requireNonNull(resourceType, "resourceType");
        if (amount <= 0) throw new IllegalArgumentException("A reward amount must be positive");
    }
}
