package com.benedetto.game_engine.effect;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

/** Immutable effect snapshot; effectId is metadata, code selects the implementation. */
public record CardEffect(Integer effectId, String code, Map<String, Object> parameters) {
    public CardEffect {
        if (parameters != null) {
            Map<String, Object> copy = new LinkedHashMap<>();
            parameters.forEach((key, value) -> copy.put(key, freeze(value)));
            parameters = Collections.unmodifiableMap(copy);
        }
    }

    private static Object freeze(Object value) {
        if (value instanceof List<?> list) return list.stream().map(CardEffect::freeze).toList();
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> copy = new LinkedHashMap<>();
            map.forEach((key, item) -> copy.put(key, freeze(item)));
            return Collections.unmodifiableMap(copy);
        }
        return value;
    }
}
