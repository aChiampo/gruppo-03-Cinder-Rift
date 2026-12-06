package com.benedetto.game_engine.effect;

/** Values derived from the current pre-damage state; never stored on a shared equipment instance. */
public record AttackAdjustment(int bonus, int minimum) {
    public static final AttackAdjustment NONE = new AttackAdjustment(0, 0);

    public AttackAdjustment combine(AttackAdjustment other) {
        return new AttackAdjustment(Math.addExact(bonus, other.bonus), Math.max(minimum, other.minimum));
    }
}
