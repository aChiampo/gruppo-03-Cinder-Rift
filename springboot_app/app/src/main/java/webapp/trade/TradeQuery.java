package webapp.trade;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.springframework.util.MultiValueMap;

/** Reject unknown/repeated parameters before building any SQL, including on single-resource reads. */
final class TradeQuery {
    private final MultiValueMap<String, String> values;
    TradeQuery(MultiValueMap<String, String> values, String... allowed) {
        this.values = values;
        Set<String> names = new HashSet<>(Arrays.asList(allowed));
        values.forEach((key, list) -> {
            if (!names.contains(key) || list.size() != 1 || list.getFirst() == null) throw TradeFailure.query();
        });
    }
    String value(String key) { return values.getFirst(key); }
    String choice(String key, String fallback, String... choices) {
        String value = value(key);
        if (value == null) return fallback;
        if (!Arrays.asList(choices).contains(value)) throw TradeFailure.query();
        return value;
    }
    Integer integer(String key, int minimum) {
        String value = value(key);
        if (value == null) return null;
        try {
            if (!value.matches("[0-9]+")) throw TradeFailure.query();
            int number = Integer.parseInt(value);
            if (number < minimum) throw TradeFailure.query();
            return number;
        } catch (NumberFormatException e) { throw TradeFailure.query(); }
    }
    Boolean bool(String key) {
        String value = choice(key, null, "true", "false");
        return value == null ? null : Boolean.valueOf(value);
    }
    Long money(String key) {
        String value = value(key);
        if (value == null) return null;
        try {
            if (!value.matches("0|[1-9][0-9]{0,9}")) throw TradeFailure.query();
            long amount = Long.parseLong(value);
            if (amount > Integer.MAX_VALUE) throw TradeFailure.query();
            return amount;
        } catch (NumberFormatException e) { throw TradeFailure.query(); }
    }
    String text(String key) {
        String value = value(key);
        if (value == null) return null;
        value = value.trim();
        if (value.isEmpty() || value.length() > 100) throw TradeFailure.query();
        return value;
    }
    Instant date(String key) {
        String value = value(key);
        if (value == null) return null;
        try {
            if (!value.endsWith("Z")) throw TradeFailure.query();
            return Instant.parse(value);
        } catch (DateTimeParseException e) { throw TradeFailure.query(); }
    }
    void requires(String dependent, String parent) {
        if (value(dependent) != null && value(parent) == null) throw TradeFailure.query();
    }
    int page() { Integer value = integer("page", 0); return value == null ? 0 : value; }
    int size() {
        Integer value = integer("size", 1);
        if (value != null && value > 100) throw TradeFailure.query();
        return value == null ? 20 : value;
    }
    String direction(String fallback) { return choice("direction", fallback, "asc", "desc"); }
    static int path(String value) {
        try {
            if (value.matches("[0-9]+") && Integer.parseInt(value) > 0) return Integer.parseInt(value);
        } catch (NumberFormatException ignored) { }
        throw new TradeFailure(400, "INVALID_PATH", "The path identifier must be a positive integer.");
    }
}
