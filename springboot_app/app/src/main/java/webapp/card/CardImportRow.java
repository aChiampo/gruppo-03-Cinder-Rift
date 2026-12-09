package webapp.card;

import java.util.List;

/** A parsed card and its position for validation diagnostics. */
public record CardImportRow(int record, CardWriteRequest card, List<CardImportEffect> effects) {
    public CardImportRow {
        effects = List.copyOf(effects);
    }

    public CardImportRow(int record, CardWriteRequest card) {
        this(record, card, List.of());
    }
}
