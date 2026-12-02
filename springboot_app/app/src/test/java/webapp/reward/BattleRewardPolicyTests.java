package webapp.reward;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BattleRewardPolicyTests {
    private final RankedPvpBattleRewardPolicy ranked = new RankedPvpBattleRewardPolicy();
    private final PveBattleRewardPolicy pve = new PveBattleRewardPolicy();

    @Test
    void rankedVictoryAndLossGrantBothPlayersTheirConfiguredAmounts() {
        var context = context(BattleRewardMode.RANKED_PVP, BattleRewardStatus.COMPLETED,
                participant(11, BattleRewardOutcome.WIN), participant(12, BattleRewardOutcome.LOSS));

        assertThat(ranked.grants(context)).containsExactly(
                grant(11, 35), grant(12, 10));
    }

    @Test
    void rankedDrawGrantsBothPlayersAndFriendlyGamesAreNeverRewarded() {
        var draw = context(BattleRewardMode.RANKED_PVP, BattleRewardStatus.COMPLETED,
                participant(11, BattleRewardOutcome.DRAW), participant(12, BattleRewardOutcome.DRAW));
        var friendly = context(BattleRewardMode.FRIENDLY, BattleRewardStatus.COMPLETED,
                participant(11, BattleRewardOutcome.WIN), participant(12, BattleRewardOutcome.LOSS));
        var failed = context(BattleRewardMode.RANKED_PVP, BattleRewardStatus.FAILED,
                participant(11, BattleRewardOutcome.WIN), participant(12, BattleRewardOutcome.LOSS));
        var cancelled = context(BattleRewardMode.RANKED_PVP, BattleRewardStatus.CANCELLED,
                participant(11, BattleRewardOutcome.WIN), participant(12, BattleRewardOutcome.LOSS));

        assertThat(ranked.grants(draw)).containsExactly(grant(11, 10), grant(12, 10));
        assertThat(ranked.grants(friendly)).isEmpty();
        assertThat(ranked.grants(failed)).isEmpty();
        assertThat(ranked.grants(cancelled)).isEmpty();
        assertThat(pve.grants(friendly)).isEmpty();
    }

    @Test
    void pveRewardsOnlyItsUserAndFailedOrCancelledBattlesHaveNoRewards() {
        var win = context(BattleRewardMode.PVE, BattleRewardStatus.COMPLETED,
                participant(11, BattleRewardOutcome.WIN));
        var loss = context(BattleRewardMode.PVE, BattleRewardStatus.COMPLETED,
                participant(11, BattleRewardOutcome.LOSS));
        var draw = context(BattleRewardMode.PVE, BattleRewardStatus.COMPLETED,
                participant(11, BattleRewardOutcome.DRAW));
        var failed = context(BattleRewardMode.PVE, BattleRewardStatus.FAILED,
                participant(11, BattleRewardOutcome.WIN));
        var cancelled = context(BattleRewardMode.PVE, BattleRewardStatus.CANCELLED,
                participant(11, BattleRewardOutcome.WIN));

        assertThat(pve.grants(win)).containsExactly(grant(11, 35));
        assertThat(pve.grants(loss)).containsExactly(grant(11, 10));
        assertThat(pve.grants(draw)).containsExactly(grant(11, 10));
        assertThat(pve.grants(failed)).isEmpty();
        assertThat(pve.grants(cancelled)).isEmpty();
    }

    @Test
    void policiesRejectMalformedCompletedMatchesInsteadOfIssuingPartialRewards() {
        var invalidRanked = context(BattleRewardMode.RANKED_PVP, BattleRewardStatus.COMPLETED,
                participant(11, BattleRewardOutcome.WIN), participant(12, BattleRewardOutcome.WIN));
        var invalidPve = context(BattleRewardMode.PVE, BattleRewardStatus.COMPLETED,
                participant(11, BattleRewardOutcome.WIN), participant(12, BattleRewardOutcome.LOSS));

        assertThatThrownBy(() -> ranked.grants(invalidRanked)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> pve.grants(invalidPve)).isInstanceOf(IllegalArgumentException.class);
    }

    private static BattleRewardContext context(
            BattleRewardMode mode, BattleRewardStatus status, BattleRewardParticipant... participants) {
        return new BattleRewardContext(mode, status, List.of(participants));
    }

    private static BattleRewardParticipant participant(int userId, BattleRewardOutcome outcome) {
        return new BattleRewardParticipant(userId, outcome);
    }

    private static BattleRewardGrant grant(int userId, long amount) {
        return new BattleRewardGrant(userId, BattleRewardResource.COBALT_SHARDS, amount);
    }
}
