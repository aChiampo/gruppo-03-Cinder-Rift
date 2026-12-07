package com.benedetto.game_engine.effect;

import com.benedetto.game_engine.model.Creature;
import java.util.List;
import java.util.Set;

public final class AttackBonusAgainstFactionsEffect implements CardEffectHandler {
    public String code() { return "ATTACK_BONUS_AGAINST_FACTIONS"; }

    public void validate(CardEffect effect) {
        EffectParameters.requireKeys(effect, Set.of("amount", "factions"), Set.of("amount", "factions"));
        EffectParameters.positiveInteger(effect, "amount");
        EffectParameters.factions(effect, "factions");
    }

    public AttackAdjustment attackAdjustment(CardEffect effect, Creature host, Creature defender) {
        boolean matches = ((List<?>) effect.parameters().get("factions")).contains(defender.getFaction().name());
        return new AttackAdjustment(matches ? EffectParameters.integer(effect, "amount") : 0, 0);
    }
}
