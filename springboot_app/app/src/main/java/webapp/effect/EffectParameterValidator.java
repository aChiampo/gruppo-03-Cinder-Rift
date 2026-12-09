package webapp.effect;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class EffectParameterValidator {
    private static final Set<String> FACTIONS =
            Set.of("CYBORG", "MOSTRI_RADIOATTIVI", "SAPIENS", "CULTISTI", "ALIENI");
    private static final Map<String, List<EffectParameterSpec>> SPECS = Map.of(
            "ATTACK_BONUS", List.of(integer("amount", true, "Attack modifier; may be positive or negative.")),
            "STARTING_DEFENSE_MODIFIER", List.of(
                    integer("amount", true, "Starting defense modifier; may be positive or negative."),
                    integer("minimum", false, "Positive minimum defense; defaults to 1.")),
            "FIRST_EXCHANGE_ATTACK_BONUS", List.of(
                    integer("amount", true, "Attack modifier removed after the first exchange.")),
            "ATTACK_BONUS_AGAINST_FACTIONS", List.of(
                    positiveInteger("amount", true, "Positive attack modifier."),
                    new EffectParameterSpec("factions", "faction[]", true,
                            "Non-empty list of distinct engine faction codes.")),
            "ATTACK_BONUS_WHEN_ENERGY_EQUAL", List.of(
                    positiveInteger("amount", true, "Positive attack modifier.")),
            "ATTACK_BONUS_WHEN_DEFENSE_LOW", List.of(
                    positiveInteger("amount", true, "Positive attack modifier."),
                    positiveInteger("threshold", true, "Positive remaining-defense threshold.")),
            "MINIMUM_ATTACK", List.of(
                    positiveInteger("minimum", true, "Positive minimum effective attack.")));

    public List<EffectParameterSpec> parameterSpecs(String code) {
        return SPECS.getOrDefault(code, List.of());
    }

    public boolean supports(String code) {
        return SPECS.containsKey(code);
    }

    public void validate(String code, Map<String, Object> parameters) {
        List<EffectParameterSpec> specs = SPECS.get(code);
        if (specs == null) throw invalid("The selected effect has no supported game-engine handler.");
        if (parameters == null) throw invalid("Effect parameters must be a JSON object.");

        Set<String> allowed = specs.stream().map(EffectParameterSpec::name)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        for (String key : parameters.keySet()) {
            if (!allowed.contains(key)) {
                throw invalid("parameters." + key, "Effect parameters contain unsupported keys for " + code + ".");
            }
        }
        for (EffectParameterSpec spec : specs) {
            Object value = parameters.get(spec.name());
            if (value == null) {
                if (spec.required()) throw invalid("parameters." + spec.name(), "Missing required effect parameter: " + spec.name() + ".");
                continue;
            }
            if (spec.type().equals("integer")) {
                if (!(value instanceof Integer integer)) {
                    throw invalid("parameters." + spec.name(), "Effect parameter " + spec.name() + " must be a 32-bit integer.");
                }
                if (requiresPositive(code, spec.name()) && integer <= 0) {
                    throw invalid("parameters." + spec.name(), "Effect parameter " + spec.name() + " must be positive.");
                }
            } else if (spec.type().equals("faction[]")) {
                validateFactions(value);
            } else {
                throw new IllegalStateException("Unsupported effect parameter type: " + spec.type());
            }
        }
    }

    private static void validateFactions(Object value) {
        if (!(value instanceof List<?> values) || values.isEmpty()) {
            throw invalid("parameters.factions", "Effect parameter factions must be a non-empty array.");
        }
        Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < values.size(); i++) {
            Object faction = values.get(i);
            if (!(faction instanceof String code) || !FACTIONS.contains(code)) {
                throw invalid("parameters.factions[" + i + "]", "Effect factions must use supported engine faction codes.");
            }
            if (!seen.add(code)) throw invalid("parameters.factions[" + i + "]", "Effect faction filters cannot contain duplicates.");
        }
    }

    private static boolean requiresPositive(String code, String name) {
        return switch (code) {
            case "STARTING_DEFENSE_MODIFIER" -> name.equals("minimum");
            case "ATTACK_BONUS_AGAINST_FACTIONS", "ATTACK_BONUS_WHEN_ENERGY_EQUAL",
                    "ATTACK_BONUS_WHEN_DEFENSE_LOW", "MINIMUM_ATTACK" -> true;
            default -> false;
        };
    }

    private static EffectParameterSpec integer(String name, boolean required, String description) {
        return new EffectParameterSpec(name, "integer", required, description);
    }

    private static EffectParameterSpec positiveInteger(String name, boolean required, String description) {
        return integer(name, required, description);
    }

    private static ResponseStatusException invalid(String message) {
        return invalid(null, message);
    }

    private static ResponseStatusException invalid(String field, String message) {
        var failure = new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        if (field != null) failure.getBody().setProperty("field", field);
        return failure;
    }
}
