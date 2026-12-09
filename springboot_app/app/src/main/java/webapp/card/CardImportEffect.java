package webapp.card;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** A portable CSV effect reference; its database ID is resolved during import. */
public record CardImportEffect(String effectCode, Map<String, Object> parameters) {
    public CardImportEffect {
        parameters = Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }
}
