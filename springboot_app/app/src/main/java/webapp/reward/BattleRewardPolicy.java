package webapp.reward;

import java.util.List;

/** Computes grants for one completed battle mode, independently from resource crediting. */
public interface BattleRewardPolicy {
    String policyCode();

    List<BattleRewardGrant> grants(BattleRewardContext context);
}
