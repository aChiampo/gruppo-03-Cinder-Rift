package webapp.card;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.json.JsonMapper;
import webapp.effect.EffectParameterValidator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CardCsvEffectsReaderTests {
    private final CardCsvReader reader = new CardCsvReader(new CardCsvEffectsReader(
            JsonMapper.builder().build(), new EffectParameterValidator()));
    private static final String HEADER = String.join(",", CardCsvReader.HEADER_WITH_EFFECTS) + "\n";
    private static final String ROW = "Scout,,,,,,,,,,,,,";

    @Test
    void parsesMultipleEffectsWithTypedParametersInArrayOrder() {
        var row = read(HEADER + ROW + "," + quote("""
                [{"effectCode":"ATTACK_BONUS","parameters":{"amount":-2}},
                 {"effectCode":"STARTING_DEFENSE_MODIFIER","parameters":{"amount":3,"minimum":1}},
                 {"effectCode":"ATTACK_BONUS_AGAINST_FACTIONS","parameters":{"amount":2,"factions":["CYBORG","ALIENI"]}}]
                """)).getFirst();
        assertThat(row.effects()).extracting(CardImportEffect::effectCode).containsExactly(
                "ATTACK_BONUS", "STARTING_DEFENSE_MODIFIER", "ATTACK_BONUS_AGAINST_FACTIONS");
        assertThat(row.effects().getFirst().parameters()).containsExactlyEntriesOf(Map.of("amount", -2));
        assertThat(row.effects().get(2).parameters().get("factions")).isEqualTo(java.util.List.of("CYBORG", "ALIENI"));
        assertThat(row.card().effects()).isEmpty();
    }

    @Test
    void acceptsBlankOrEmptyEffectsAndTheLegacyHeader() {
        for (String cell : new String[]{"", "[]", "  []  "}) {
            assertThat(read(HEADER + ROW + "," + quote(cell)).getFirst().effects()).isEmpty();
        }
        assertThat(read(String.join(",", CardCsvReader.HEADER) + "\n" + ROW).getFirst().effects()).isEmpty();
    }

    @Test
    void requiresRowsToMatchTheSelectedHeaderAndRejectsRenamedEffectsColumn() {
        assertThatThrownBy(() -> read(HEADER + ROW)).isInstanceOf(CardImportFailure.class);
        assertThatThrownBy(() -> read(String.join(",", CardCsvReader.HEADER) + "\n" + ROW + ",[]"))
                .isInstanceOf(CardImportFailure.class);
        assertThatThrownBy(() -> read(HEADER.replace(",effects", ",effect") + ROW + ",[]"))
                .isInstanceOf(CardImportFailure.class);
    }

    @Test
    void usesLogicalRecordNumbersAfterMultilineJson() {
        String valid = "[\n{\"effectCode\":\"ATTACK_BONUS\",\"parameters\":{\"amount\":2}}\n]";
        assertThatThrownBy(() -> read(HEADER + ROW + "," + quote(valid) + "\n" + ROW + "," + quote("[null]")))
                .isInstanceOf(CardImportFailure.class).satisfies(failure ->
                        assertThat(((CardImportFailure) failure).getBody().getProperties())
                                .containsEntry("record", 3).containsEntry("field", "effects[0]"));
    }

    @ParameterizedTest
    @MethodSource("invalidEffects")
    void rejectsMalformedEffectsWithRecordAndField(String json, String field) {
        assertThatThrownBy(() -> read(HEADER + ROW + "," + quote(json)))
                .isInstanceOf(CardImportFailure.class).satisfies(failure -> {
                    var error = (CardImportFailure) failure;
                    assertThat(error.getStatusCode().value()).isEqualTo(400);
                    assertThat(error.getBody().getProperties()).containsEntry("record", 2).containsEntry("field", field);
                });
    }

    static Stream<Arguments> invalidEffects() {
        return Stream.of(
                Arguments.of("null", "effects"), Arguments.of("{}", "effects"), Arguments.of("true", "effects"),
                Arguments.of("[", "effects"), Arguments.of("[] []", "effects"), Arguments.of("[null]", "effects[0]"),
                Arguments.of("[1]", "effects[0]"), Arguments.of("[[]]", "effects[0]"),
                Arguments.of("[{}]", "effects[0].effectCode"),
                Arguments.of("[{\"effectCode\":1,\"parameters\":{}}]", "effects[0].effectCode"),
                Arguments.of(effect("UNKNOWN_EFFECT", "{}"), "effects[0].effectCode"),
                Arguments.of(effect("attack_bonus", "{}"), "effects[0].effectCode"),
                Arguments.of("[{\"effectCode\":\"ATTACK_BONUS\"}]", "effects[0].parameters"),
                Arguments.of(effect("ATTACK_BONUS", "null"), "effects[0].parameters"),
                Arguments.of(effect("ATTACK_BONUS", "[]"), "effects[0].parameters"),
                Arguments.of(effect("ATTACK_BONUS", "{}"), "effects[0].parameters.amount"),
                Arguments.of(effect("ATTACK_BONUS", "{\"amount\":\"2\"}"), "effects[0].parameters.amount"),
                Arguments.of(effect("ATTACK_BONUS", "{\"amount\":true}"), "effects[0].parameters.amount"),
                Arguments.of(effect("ATTACK_BONUS", "{\"amount\":2.0}"), "effects[0].parameters.amount"),
                Arguments.of(effect("ATTACK_BONUS", "{\"amount\":2147483648}"), "effects[0].parameters.amount"),
                Arguments.of(effect("ATTACK_BONUS", "{\"amount\":null}"), "effects[0].parameters.amount"),
                Arguments.of(effect("ATTACK_BONUS", "{\"amount\":2,\"extra\":1}"), "effects[0].parameters.extra"),
                Arguments.of(effect("ATTACK_BONUS", "{\"amount\":2,\"amount\":3}"), "effects"),
                Arguments.of("[{\"effectCode\":\"ATTACK_BONUS\",\"parameters\":{\"amount\":2},\"effectId\":1}]", "effects[0].effectId"),
                Arguments.of("[{\"effectCode\":\"ATTACK_BONUS\",\"parameters\":{\"amount\":2},\"executionOrder\":1}]", "effects[0].executionOrder"),
                Arguments.of(effect("STARTING_DEFENSE_MODIFIER", "{\"amount\":2,\"minimum\":0}"), "effects[0].parameters.minimum"),
                Arguments.of(effect("ATTACK_BONUS_WHEN_ENERGY_EQUAL", "{\"amount\":0}"), "effects[0].parameters.amount"),
                Arguments.of(effect("ATTACK_BONUS_WHEN_DEFENSE_LOW", "{\"amount\":2,\"threshold\":-1}"), "effects[0].parameters.threshold"),
                Arguments.of(effect("MINIMUM_ATTACK", "{\"minimum\":0}"), "effects[0].parameters.minimum"),
                Arguments.of(effect("ATTACK_BONUS_AGAINST_FACTIONS", "{\"amount\":2,\"factions\":[]}"), "effects[0].parameters.factions"),
                Arguments.of(effect("ATTACK_BONUS_AGAINST_FACTIONS", "{\"amount\":2,\"factions\":[\"SAP\"]}"), "effects[0].parameters.factions[0]"),
                Arguments.of(effect("ATTACK_BONUS_AGAINST_FACTIONS", "{\"amount\":2,\"factions\":[\"CYBORG\",\"CYBORG\"]}"), "effects[0].parameters.factions[1]")
        );
    }

    private static String effect(String code, String parameters) {
        return "[{\"effectCode\":\"" + code + "\",\"parameters\":" + parameters + "}]";
    }

    private static String quote(String text) { return "\"" + text.replace("\"", "\"\"") + "\""; }
    private java.util.List<CardImportRow> read(String csv) {
        return reader.read(new MockMultipartFile("file", "cards.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)));
    }
}
