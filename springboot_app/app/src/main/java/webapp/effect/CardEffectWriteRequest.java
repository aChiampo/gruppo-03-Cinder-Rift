package webapp.effect;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.validation.constraints.Positive;

public record CardEffectWriteRequest(
        @Positive Integer effectId,
        Map<String, Object> parameters,
        @Positive Integer executionOrder) {

    public CardEffectWriteRequest {
        parameters = parameters == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }
}
