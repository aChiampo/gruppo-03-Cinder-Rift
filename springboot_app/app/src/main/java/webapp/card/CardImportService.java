package webapp.card;

import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import webapp.locking.TransactionLocks;

/** Creates an entire validated CSV batch under the existing catalog write guard. */
@Service
public class CardImportService {
    private final TransactionLocks locks;
    private final CardImportValidator validator;
    private final CardManagementRepository cards;

    public CardImportService(TransactionLocks locks, CardImportValidator validator, CardManagementRepository cards) {
        this.locks = locks;
        this.validator = validator;
        this.cards = cards;
    }

    @Transactional
    public CardImportResult importCards(List<CardImportRow> rows) {
        locks.catalogChange();
        List<CardImportRow> validated = validator.validate(rows);
        List<Integer> ids = new ArrayList<>();
        for (CardImportRow row : validated) {
            try {
                ids.add(cards.create(row.card()));
            } catch (DataIntegrityViolationException failure) {
                throw new CardImportFailure(HttpStatus.CONFLICT, row.record(), null,
                        "The card conflicts with catalog constraints; the entire import was rolled back");
            }
        }
        return new CardImportResult(ids.size(), ids);
    }
}
