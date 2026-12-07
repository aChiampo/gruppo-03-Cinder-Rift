package com.benedetto.game_engine.effect;

import com.benedetto.game_engine.model.Creature;

/** Stateless behavior; mutable effect state belongs to the individual battle host. */
public interface CardEffectHandler {
    String code();
    void validate(CardEffect effect);
    default void onEnter(CardEffect effect, EffectContext context) {}
    default void afterExchange(CardEffect effect, EffectContext context) {}
    /** Returns an exchange-local contribution, or null when this handler only uses lifecycle hooks. */
    default AttackAdjustment attackAdjustment(CardEffect effect, Creature host, Creature defender) { return null; }
}
