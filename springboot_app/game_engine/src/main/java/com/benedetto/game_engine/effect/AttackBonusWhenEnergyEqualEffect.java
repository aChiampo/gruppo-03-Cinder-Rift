package com.benedetto.game_engine.effect;

import com.benedetto.game_engine.model.Creature;
import java.util.Set;

public final class AttackBonusWhenEnergyEqualEffect implements CardEffectHandler {
    public String code() { return "ATTACK_BONUS_WHEN_ENERGY_EQUAL"; }

    public void validate(CardEffect effect) {
        EffectParameters.require(effect, Set.of("amount"), Set.of("amount"));
        EffectParameters.positiveInteger(effect, "amount");
    }

    public AttackAdjustment attackAdjustment(CardEffect effect, Creature host, Creature defender) {
        return new AttackAdjustment(host.getEnergyCost() == defender.getEnergyCost()
                ? EffectParameters.integer(effect, "amount") : 0, 0);
    }
}
