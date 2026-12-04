package webapp.reward;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PveBattleRewardPolicy implements BattleRewardPolicy {
    private static final long WIN_REWARD = 35;
    private static final long LOSS_REWARD = 10;
    private static final long DRAW_REWARD = 10;

    @Override
    public String policyCode() {
        return "PVE";
    }

    @Override
    public List<BattleRewardGrant> grants(BattleRewardContext context) {
        if (context.status() != BattleRewardStatus.COMPLETED || context.mode() == BattleRewardMode.FRIENDLY) {
            return List.of();
        }
        if (context.mode() != BattleRewardMode.PVE) {
            throw new IllegalArgumentException("The PvE policy requires a PvE battle");
        }
        if (context.participants().size() != 1) {
            throw new IllegalArgumentException("A PvE battle must have exactly one user participant");
        }

        var participant = context.participants().getFirst();
        long amount = switch (participant.outcome()) {
            case WIN -> WIN_REWARD;
            case LOSS -> LOSS_REWARD;
            case DRAW -> DRAW_REWARD;
        };
        return List.of(new BattleRewardGrant(
                participant.userId(), BattleRewardResource.COBALT_SHARDS, amount));
    }
}
