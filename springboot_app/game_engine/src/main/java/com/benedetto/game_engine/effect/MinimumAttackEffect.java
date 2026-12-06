package com.benedetto.game_engine.effect;

import com.benedetto.game_engine.model.Creature;
import java.util.Set;

public final class MinimumAttackEffect implements CardEffectHandler {
    public String code() { return "MINIMUM_ATTACK"; }

    public void validate(CardEffect effect) {
        EffectParameters.require(effect, Set.of("minimum"), Set.of("minimum"));
        EffectParameters.positiveInteger(effect, "minimum");
    }

    public AttackAdjustment attackAdjustment(CardEffect effect, Creature host, Creature defender) {
        return new AttackAdjustment(0, EffectParameters.integer(effect, "minimum"));
    }
}
