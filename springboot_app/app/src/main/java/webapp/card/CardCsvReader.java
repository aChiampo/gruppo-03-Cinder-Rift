package webapp.card;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** Reads the bounded, comma-separated UTF-8 administrative card format. */
@Service
public class CardCsvReader {
    public static final int MAX_BYTES = 1_048_576;
    public static final int MAX_CARDS = 1_000;
    public static final List<String> HEADER = List.of("name", "description", "typeId", "energyCost", "power",
            "rarityId", "attack", "defense", "factionId", "expansionId", "standardImageUrl",
            "extendedArtImageUrl", "fullArtImageUrl", "alternateArtImageUrl");
    public static final List<String> HEADER_WITH_EFFECTS = java.util.stream.Stream
            .concat(HEADER.stream(), java.util.stream.Stream.of("effects")).toList();
    private static final List<String> ART_CODES = List.of("STANDARD", "EXTENDED_ART", "FULL_ART", "ALTERNATE_ART");
    private final CardCsvEffectsReader effects;

    public CardCsvReader(CardCsvEffectsReader effects) {
        this.effects = effects;
    }

    public List<CardImportRow> read(MultipartFile file) {
        if (file == null || file.isEmpty()) throw invalid(null, null, "Select a nonempty CSV file");
        if (file.getOriginalFilename() == null
                || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw invalid(null, null, "The file must have a .csv extension");
        }
        if (file.getSize() > MAX_BYTES) throw tooLarge();
        String csv;
        try (var input = file.getInputStream()) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw tooLarge();
            csv = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException failure) {
            throw invalid(null, null, "The file must be valid UTF-8");
        } catch (IOException failure) {
            throw invalid(null, null, "The CSV file could not be read");
        }
        if (csv.startsWith("\uFEFF")) csv = csv.substring(1);
        if (csv.indexOf('\0') >= 0) throw invalid(null, null, "NUL characters are not allowed");
        List<List<String>> records = parse(csv);
        if (records.isEmpty() || !(records.getFirst().equals(HEADER) || records.getFirst().equals(HEADER_WITH_EFFECTS))) {
            throw invalid(1, null, "Expected header: " + String.join(",", HEADER) + "; optionally followed by ,effects");
        }
        int columns = records.getFirst().size();
        if (records.size() == 1) throw invalid(null, null, "The file must contain at least one card");
        List<CardImportRow> cards = new ArrayList<>();
        Set<String> imageUrls = new HashSet<>();
        for (int i = 1; i < records.size(); i++) {
            int record = i + 1;
            List<String> values = records.get(i).stream().map(String::strip).toList();
            if (values.size() != columns) throw invalid(record, null, "Expected " + columns + " columns");
            if (values.getFirst().isBlank()) throw invalid(record, "name", "A card name is required");
            List<CardArtworkWriteRequest> artworks = new ArrayList<>();
            for (int art = 0; art < ART_CODES.size(); art++) {
                String url = nullable(values.get(10 + art));
                if (url != null && !imageUrls.add(url)) {
                    throw new CardImportFailure(HttpStatus.CONFLICT, record, HEADER.get(10 + art),
                            "Artwork image URLs must be unique within the file");
                }
                if (art == 0 || url != null) artworks.add(new CardArtworkWriteRequest(ART_CODES.get(art), url));
            }
            cards.add(new CardImportRow(record, new CardWriteRequest(values.getFirst(), nullable(values.get(1)),
                    number(values, 2, record, true), number(values, 3, record, false),
                    number(values, 4, record, false), number(values, 5, record, true),
                    number(values, 6, record, false), number(values, 7, record, false),
                    number(values, 8, record, true), number(values, 9, record, true), List.copyOf(artworks)),
                    columns == HEADER_WITH_EFFECTS.size() ? effects.read(values.getLast(), record) : List.of()));
        }
        return List.copyOf(cards);
    }

    private static Integer number(List<String> values, int index, int record, boolean positive) {
        String value = values.get(index);
        if (value.isEmpty()) return null;
        try {
            if (!value.matches("[+-]?[0-9]+")) throw new NumberFormatException();
            int number = Integer.parseInt(value);
            if (positive && number <= 0) throw new NumberFormatException();
            return number;
        } catch (NumberFormatException failure) {
            throw invalid(record, HEADER.get(index), positive ? "Expected a positive 32-bit integer"
                    : "Expected a signed 32-bit integer");
        }
    }

    private static String nullable(String value) {
        return value.isEmpty() ? null : value;
    }

    private static List<List<String>> parse(String csv) {
        List<List<String>> records = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean closedQuote = false;
        boolean started = false;
        for (int i = 0; i < csv.length(); i++) {
            char c = csv.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                        closedQuote = true;
                    }
                } else field.append(c);
                continue;
            }
            if (closedQuote && c != ',' && c != '\r' && c != '\n') {
                throw invalid(records.size() + 1, null, "Unexpected characters after a closing quote");
            }
            if (c == '"') {
                if (started) throw invalid(records.size() + 1, null, "Quote inside an unquoted field");
                quoted = true;
                started = true;
            } else if (c == ',' || c == '\r' || c == '\n') {
                row.add(field.toString());
                field.setLength(0);
                started = false;
                closedQuote = false;
                if (row.size() > HEADER_WITH_EFFECTS.size()) throw invalid(records.size() + 1, null, "Too many columns");
                if (c != ',') {
                    addRecord(records, row);
                    row = new ArrayList<>();
                    if (c == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') i++;
                }
            } else {
                field.append(c);
                started = true;
            }
        }
        if (quoted) throw invalid(records.size() + 1, null, "Unclosed quoted field");
        if (started || closedQuote || !row.isEmpty()) {
            row.add(field.toString());
            addRecord(records, row);
        }
        return records;
    }

    private static void addRecord(List<List<String>> records, List<String> row) {
        if (records.size() > MAX_CARDS) throw invalid(records.size() + 1, null, "At most 1000 cards are allowed");
        records.add(row);
    }

    private static CardImportFailure invalid(Integer record, String field, String detail) {
        return new CardImportFailure(HttpStatus.BAD_REQUEST, record, field, detail);
    }

    private static CardImportFailure tooLarge() {
        return new CardImportFailure(HttpStatus.PAYLOAD_TOO_LARGE, null, null, "The file exceeds 1 MiB");
    }
}
