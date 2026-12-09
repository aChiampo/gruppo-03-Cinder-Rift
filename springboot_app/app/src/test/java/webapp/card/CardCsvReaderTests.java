package webapp.card;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.json.JsonMapper;
import webapp.effect.EffectParameterValidator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CardCsvReaderTests {
    private final CardCsvReader reader = new CardCsvReader(new CardCsvEffectsReader(
            JsonMapper.builder().build(), new EffectParameterValidator()));
    private static final String HEADER = String.join(",", CardCsvReader.HEADER) + "\n";
    private static final String ROW = "Scout,Description,1,2,3,1,4,5,1,1,/standard.webp,,,";

    @Test
    void readsBomCrLfQuotedTextAndAllVariants() {
        var card = read("\uFEFF" + HEADER.replace("\n", "\r\n")
                + "\"Scout, \"\"Alpha\"\"\",\"First\r\nsecond\",1,2,3,1,4,5,1,1,/s,/e,/f,/a\r\n")
                .getFirst().card();
        assertThat(card.name()).isEqualTo("Scout, \"Alpha\"");
        assertThat(card.description()).isEqualTo("First\r\nsecond");
        assertThat(card.typeId()).isEqualTo(1);
        assertThat(card.effects()).isEmpty();
        assertThat(card.energyCost()).isEqualTo(2);
        assertThat(card.power()).isEqualTo(3);
        assertThat(card.rarityId()).isEqualTo(1);
        assertThat(card.attack()).isEqualTo(4);
        assertThat(card.defense()).isEqualTo(5);
        assertThat(card.factionId()).isEqualTo(1);
        assertThat(card.expansionId()).isEqualTo(1);
        assertThat(card.artworks()).extracting(CardArtworkWriteRequest::artCode)
                .containsExactly("STANDARD", "EXTENDED_ART", "FULL_ART", "ALTERNATE_ART");
    }

    @Test
    void supportsEmptyValuesTrimmingAndSignedIntegerBoundaries() {
        var card = read(HEADER + " Scout , ,,-2147483648,2147483647,,0,-1,,,,,,").getFirst().card();
        assertThat(card.name()).isEqualTo("Scout");
        assertThat(card.description()).isNull();
        assertThat(card.typeId()).isNull();
        assertThat(card.energyCost()).isEqualTo(Integer.MIN_VALUE);
        assertThat(card.power()).isEqualTo(Integer.MAX_VALUE);
        assertThat(card.artworks()).containsExactly(new CardArtworkWriteRequest("STANDARD", null));
    }

    @Test
    void downloadableTemplateUsesTheActualFormat() throws Exception {
        var rows = read(Files.readString(Path.of("../../cinder-rift/public/templates/cards-import.csv")));
        assertThat(rows).hasSize(2);
        assertThat(rows.getFirst().card().description()).isEqualTo("Example description, with a comma");
        assertThat(rows.getFirst().effects()).isEmpty();
        assertThat(rows.get(1).effects()).extracting(CardImportEffect::effectCode)
                .containsExactly("ATTACK_BONUS", "STARTING_DEFENSE_MODIFIER");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "name\nScout", "name;description\nScout", "\n", "NAME"})
    void rejectsWrongOrEmptyHeader(String input) {
        assertThatThrownBy(() -> read(input)).isInstanceOf(CardImportFailure.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"unclosed", "bad\"quote", "\"closed\"suffix", "Scout", ",,,,,,,,,,,,,",
            "Scout,,0,,,,,,,,,,,", "Scout,,1.5,,,,,,,,,,,", "Scout,,,2147483648,,,,,,,,,,",
            "Scout,,,NaN,,,,,,,,,,", "Scout,,,,,,,,,,,,,,", "Scout,\u0000,,,,,,,,,,,,"})
    void rejectsMalformedRows(String row) {
        assertThatThrownBy(() -> read(HEADER + row)).isInstanceOf(CardImportFailure.class);
    }

    @Test
    void rejectsHeaderOnlyAndBlankRecords() {
        assertThatThrownBy(() -> read(HEADER)).isInstanceOf(CardImportFailure.class);
        assertThatThrownBy(() -> read(HEADER + ROW + "\n\n")).isInstanceOf(CardImportFailure.class)
                .satisfies(failure -> assertThat(((CardImportFailure) failure).getBody().getProperties())
                        .containsEntry("record", 3));
    }

    @Test
    void reportsLogicalRecordAfterMultilineDescription() {
        assertThatThrownBy(() -> read(HEADER + ROW.replace("Description", "\"Line\nTwo\"")
                + "\nScout,,0,,,,,,,,,,,"))
                .isInstanceOf(CardImportFailure.class).satisfies(failure -> {
                    var error = (CardImportFailure) failure;
                    assertThat(error.getBody().getProperties()).containsEntry("record", 3).containsEntry("field", "typeId");
                });
    }

    @Test
    void rejectsDuplicateImageUrlsAcrossCardsAndVariants() {
        assertThatThrownBy(() -> read(HEADER + ROW + "\n" + ROW)).isInstanceOf(CardImportFailure.class)
                .satisfies(failure -> assertThat(((CardImportFailure) failure).getStatusCode().value()).isEqualTo(409));
        assertThatThrownBy(() -> read(HEADER + ROW.replace("/standard.webp,,,", "/same,/same,,")))
                .isInstanceOf(CardImportFailure.class);
    }

    @Test
    void enforcesCardLimitIncludingBoundary() {
        String row = ROW.replace("/standard.webp", "") + "\n";
        assertThat(read(HEADER + row.repeat(CardCsvReader.MAX_CARDS))).hasSize(CardCsvReader.MAX_CARDS);
        assertThatThrownBy(() -> read(HEADER + row.repeat(CardCsvReader.MAX_CARDS + 1)))
                .isInstanceOf(CardImportFailure.class);
    }

    @Test
    void rejectsOversizeFilesInvalidEncodingAndWrongExtension() {
        assertThatThrownBy(() -> reader.read(new MockMultipartFile("file", "cards.csv", "text/csv",
                new byte[CardCsvReader.MAX_BYTES + 1]))).isInstanceOf(CardImportFailure.class)
                .satisfies(failure -> assertThat(((CardImportFailure) failure).getStatusCode().value()).isEqualTo(413));
        assertThatThrownBy(() -> reader.read(new MockMultipartFile("file", "cards.csv", "text/csv",
                new byte[]{(byte) 0xC3, 0x28}))).isInstanceOf(CardImportFailure.class);
        assertThatThrownBy(() -> reader.read(new MockMultipartFile("file", "cards.txt", "text/csv",
                ROW.getBytes(StandardCharsets.UTF_8)))).isInstanceOf(CardImportFailure.class);
        assertThatThrownBy(() -> reader.read(null)).isInstanceOf(CardImportFailure.class);
    }

    private java.util.List<CardImportRow> read(String csv) {
        return reader.read(new MockMultipartFile("file", "cards.CSV", "application/octet-stream",
                csv.getBytes(StandardCharsets.UTF_8)));
    }
}
