package com.benedetto.game_engine.effect;

import java.util.Set;
import java.util.List;
import com.benedetto.game_engine.model.Faction;

final class EffectParameters {
    private EffectParameters() {}

    static void require(CardEffect effect, Set<String> required, Set<String> allowed) {
        requireKeys(effect, required, allowed);
        if (effect.parameters().values().stream().anyMatch(v -> !(v instanceof Integer))) {
            throw new IllegalArgumentException("Invalid integer parameters for effect " + effect.code());
        }
    }

    static void requireKeys(CardEffect effect, Set<String> required, Set<String> allowed) {
        var parameters = effect.parameters();
        if (parameters == null || !parameters.keySet().containsAll(required)
                || !allowed.containsAll(parameters.keySet())) {
            throw new IllegalArgumentException("Invalid parameters for effect " + effect.code());
        }
    }

    static void positiveInteger(CardEffect effect, String key) {
        if (!(effect.parameters().get(key) instanceof Integer value) || value <= 0) {
            throw new IllegalArgumentException(key + " must be a positive integer for effect " + effect.code());
        }
    }

    static void factions(CardEffect effect, String key) {
        if (!(effect.parameters().get(key) instanceof List<?> values) || values.isEmpty()) {
            throw new IllegalArgumentException(key + " must be a nonempty faction array");
        }
        for (Object value : values) {
            if (!(value instanceof String name)) throw new IllegalArgumentException("Faction must be a string");
            Faction.valueOf(name);
        }
        if (values.stream().distinct().count() != values.size()) {
            throw new IllegalArgumentException("Faction filters must not contain duplicates");
        }
    }
    static int integer(CardEffect effect, String key) {
        return (Integer) effect.parameters().get(key);
    }

    static int integer(CardEffect effect, String key, int defaultValue) {
        return (Integer) effect.parameters().getOrDefault(key, defaultValue);
    }
}
