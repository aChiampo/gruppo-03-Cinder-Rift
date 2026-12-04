package webapp.card;

import java.util.Optional;

import org.springframework.stereotype.Service;
import webapp.locking.TransactionLocks;
import org.springframework.transaction.annotation.Transactional;

/** Provides filtered and paginated catalog reads. */
@Service
public class CardCatalogService {
    private final TransactionLocks locks;
    private final CardCatalogRepository cards;

    public CardCatalogService(CardCatalogRepository cards, TransactionLocks locks) {
        this.cards = cards;
        this.locks = locks;
    }

    @Transactional(readOnly = true)
    public CardPage<CardCatalogItem> search(CardSearchCriteria criteria) {
        locks.catalogUse();
        long total = cards.count(criteria);
        int totalPages = total == 0 ? 0 : Math.toIntExact((total + criteria.size() - 1) / criteria.size());
        return new CardPage<>(cards.findPage(criteria), criteria.page(), criteria.size(), total, totalPages);
    }

    @Transactional(readOnly = true)
    public Optional<CardCatalogItem> findById(int cardId) {
        locks.catalogUse();
        return cards.findById(cardId);
    }
}
