package webapp.effect;

import java.util.List;

public record EffectDefinition(
        int id,
        String code,
        String description,
        List<EffectParameterSpec> parameterSpecs) {
}
