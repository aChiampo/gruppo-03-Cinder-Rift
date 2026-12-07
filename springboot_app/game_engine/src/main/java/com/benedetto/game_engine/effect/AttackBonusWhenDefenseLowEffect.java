package com.benedetto.game_engine.effect;

import com.benedetto.game_engine.model.Creature;
import java.util.Set;

public final class AttackBonusWhenDefenseLowEffect implements CardEffectHandler {
    public String code() { return "ATTACK_BONUS_WHEN_DEFENSE_LOW"; }

    public void validate(CardEffect effect) {
        EffectParameters.require(effect, Set.of("amount", "threshold"), Set.of("amount", "threshold"));
        EffectParameters.positiveInteger(effect, "amount");
        EffectParameters.positiveInteger(effect, "threshold");
    }

    public AttackAdjustment attackAdjustment(CardEffect effect, Creature host, Creature defender) {
        return new AttackAdjustment(host.getCurrentDef() <= EffectParameters.integer(effect, "threshold")
                ? EffectParameters.integer(effect, "amount") : 0, 0);
    }
}
