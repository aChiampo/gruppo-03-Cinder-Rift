package webapp.card;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Reuses catalog validation before any row in an import is persisted. */
@Service
public class CardImportValidator {
    private final CardManagementService cards;

    public CardImportValidator(CardManagementService cards) {
        this.cards = cards;
    }

    public void validate(List<CardImportRow> rows) {
        for (CardImportRow row : rows) {
            try {
                cards.validate(row.card(), null);
            } catch (ResponseStatusException failure) {
                throw new CardImportFailure(HttpStatus.valueOf(failure.getStatusCode().value()),
                        row.record(), null, failure.getReason());
            }
        }
    }
}
