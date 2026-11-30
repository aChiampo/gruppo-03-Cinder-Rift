package webapp.reward;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class RankedPvpBattleRewardPolicy implements BattleRewardPolicy {
    private static final long WIN_REWARD = 35;
    private static final long LOSS_REWARD = 10;
    private static final long DRAW_REWARD = 10;

    @Override
    public String policyCode() {
        return "RANKED_PVP";
    }

    @Override
    public List<BattleRewardGrant> grants(BattleRewardContext context) {
        if (context.status() != BattleRewardStatus.COMPLETED || context.mode() == BattleRewardMode.FRIENDLY) {
            return List.of();
        }
        if (context.mode() != BattleRewardMode.RANKED_PVP) {
            throw new IllegalArgumentException("The Ranked PvP policy requires a Ranked PvP battle");
        }
        if (context.participants().size() != 2) {
            throw new IllegalArgumentException("A Ranked PvP battle must have two participants");
        }

        var first = context.participants().get(0);
        var second = context.participants().get(1);
        if (first.outcome() == BattleRewardOutcome.DRAW && second.outcome() == BattleRewardOutcome.DRAW) {
            return List.of(grant(first.userId(), DRAW_REWARD), grant(second.userId(), DRAW_REWARD));
        }
        if (!isWinLossPair(first.outcome(), second.outcome())) {
            throw new IllegalArgumentException("A completed Ranked PvP battle must have one winner or be a draw");
        }
        return List.of(grant(first.userId(), amountFor(first.outcome())),
                grant(second.userId(), amountFor(second.outcome())));
    }

    private static boolean isWinLossPair(BattleRewardOutcome first, BattleRewardOutcome second) {
        return (first == BattleRewardOutcome.WIN && second == BattleRewardOutcome.LOSS)
                || (first == BattleRewardOutcome.LOSS && second == BattleRewardOutcome.WIN);
    }

    private static long amountFor(BattleRewardOutcome outcome) {
        return switch (outcome) {
            case WIN -> WIN_REWARD;
            case LOSS -> LOSS_REWARD;
            case DRAW -> DRAW_REWARD;
        };
    }

    private static BattleRewardGrant grant(int userId, long amount) {
        return new BattleRewardGrant(userId, BattleRewardResource.COBALT_SHARDS, amount);
    }
}
