package webapp.effect;

import tools.jackson.databind.JsonNode;

public record CardEffectItem(
        int id,
        int effectId,
        String code,
        String description,
        JsonNode parameters,
        int executionOrder) {
}
