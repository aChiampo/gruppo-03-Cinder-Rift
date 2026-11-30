package webapp.reward;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

public record BattleRewardContext(
        BattleRewardMode mode,
        BattleRewardStatus status,
        List<BattleRewardParticipant> participants) {
    public BattleRewardContext {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(status, "status");
        participants = List.copyOf(participants);
        var userIds = new HashSet<Integer>();
        for (var participant : participants) {
            if (!userIds.add(participant.userId())) {
                throw new IllegalArgumentException("A user can participate only once in a battle");
            }
        }
    }
}
