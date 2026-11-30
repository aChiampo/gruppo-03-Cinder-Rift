package webapp.reward;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import webapp.economy.CreditService;

/** Records battle rewards and credits them atomically with the caller's battle transaction. */
@Service
public class BattleRewardService {
    private final Map<BattleRewardMode, BattleRewardPolicy> policies;
    private final JdbcClient jdbc;
    private final CreditService credits;

    public BattleRewardService(List<BattleRewardPolicy> policies, JdbcClient jdbc, CreditService credits) {
        var configuredPolicies = new EnumMap<BattleRewardMode, BattleRewardPolicy>(BattleRewardMode.class);
        for (var policy : policies) {
            BattleRewardMode mode = BattleRewardMode.valueOf(policy.policyCode());
            if (mode == BattleRewardMode.FRIENDLY || configuredPolicies.putIfAbsent(mode, policy) != null) {
                throw new IllegalStateException("Battle reward policies must be unique and rewardable");
            }
        }
        if (!configuredPolicies.containsKey(BattleRewardMode.RANKED_PVP)
                || !configuredPolicies.containsKey(BattleRewardMode.PVE)) {
            throw new IllegalStateException("Ranked PvP and PvE reward policies are required");
        }
        this.policies = Map.copyOf(configuredPolicies);
        this.jdbc = jdbc;
        this.credits = credits;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public List<BattleRewardView> award(int battleHistoryId, BattleRewardContext context) {
        if (battleHistoryId <= 0) throw new IllegalArgumentException("Battle history ID must be positive");
        if (context.status() != BattleRewardStatus.COMPLETED || context.mode() == BattleRewardMode.FRIENDLY) {
            return List.of();
        }

        BattleRewardPolicy policy = policies.get(context.mode());
        if (policy == null) throw new IllegalStateException("No reward policy is configured for this battle mode");
        List<BattleRewardGrant> grants = policy.grants(context).stream()
                .sorted(Comparator.comparingInt(BattleRewardGrant::userId))
                .toList();
        var recorded = new ArrayList<BattleRewardView>(grants.size());
        for (var grant : grants) {
            int amount = Math.toIntExact(grant.amount());
            jdbc.sql("""
                    INSERT INTO battle_rewards (
                        battle_history_id, user_id, policy_code, resource_type, amount
                    ) VALUES (:battle, :user, :policy, :resource, :amount)
                    """)
                    .param("battle", battleHistoryId)
                    .param("user", grant.userId())
                    .param("policy", policy.policyCode())
                    .param("resource", grant.resourceType().name())
                    .param("amount", amount)
                    .update();
            credits.creditScaglie(grant.userId(), grant.amount());
            recorded.add(new BattleRewardView(
                    grant.userId(), policy.policyCode(), grant.resourceType(), amount));
        }
        return List.copyOf(recorded);
    }
}
