package webapp.card;

import java.util.List;

/** Generated card IDs in CSV order, returned only after the transaction succeeds. */
public record CardImportResult(int importedCount, List<Integer> cardIds) {
    public CardImportResult {
        cardIds = List.copyOf(cardIds);
    }
}
