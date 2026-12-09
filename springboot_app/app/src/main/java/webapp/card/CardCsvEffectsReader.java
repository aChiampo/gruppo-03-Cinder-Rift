package webapp.card;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import webapp.effect.EffectParameterValidator;

/** Parses the optional effects cell without coercing JSON values or assigning IDs. */
@Component
public class CardCsvEffectsReader {
    private static final Set<String> FIELDS = Set.of("effectCode", "parameters");
    private final JsonMapper json;
    private final EffectParameterValidator parameters;

    public CardCsvEffectsReader(JsonMapper json, EffectParameterValidator parameters) {
        this.json = json.rebuild().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY).build();
        this.parameters = parameters;
    }

    public List<CardImportEffect> read(String cell, int record) {
        if (cell.isBlank()) return List.of();
        JsonNode entries;
        try {
            entries = json.readTree(cell);
        } catch (JacksonException failure) {
            throw invalid(record, "effects", "Expected valid JSON with unique object keys");
        }
        if (entries == null || !entries.isArray()) throw invalid(record, "effects", "Expected a JSON array");
        List<CardImportEffect> effects = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            String field = "effects[" + i + "]";
            JsonNode entry = entries.get(i);
            if (!entry.isObject()) throw invalid(record, field, "Expected an effect object");
            for (var property : entry.properties()) {
                if (!FIELDS.contains(property.getKey())) {
                    throw invalid(record, field + "." + property.getKey(), "Unsupported effect property");
                }
            }
            JsonNode code = entry.get("effectCode");
            if (code == null || !code.isString() || code.asString().isBlank() || !parameters.supports(code.asString())) {
                throw invalid(record, field + ".effectCode", "Expected a supported effect code");
            }
            JsonNode values = entry.get("parameters");
            if (values == null || !values.isObject()) {
                throw invalid(record, field + ".parameters", "Expected a JSON object");
            }
            Map<String, Object> parsed = json.convertValue(values, new TypeReference<Map<String, Object>>() {});
            try {
                parameters.validate(code.asString(), parsed);
            } catch (ResponseStatusException failure) {
                var properties = failure.getBody().getProperties();
                String parameter = properties != null && properties.get("field") instanceof String name
                        ? name : "parameters";
                throw invalid(record, field + "." + parameter, failure.getReason());
            }
            effects.add(new CardImportEffect(code.asString(), parsed));
        }
        return List.copyOf(effects);
    }

    private static CardImportFailure invalid(int record, String field, String detail) {
        return new CardImportFailure(HttpStatus.BAD_REQUEST, record, field, detail);
    }
}
