package webapp.collection;

import java.util.Optional;

import webapp.card.CardPage;
import webapp.card.CardSearchCriteria;

import org.springframework.stereotype.Service;
import webapp.locking.TransactionLocks;
import org.springframework.transaction.annotation.Transactional;

/** Provides an authenticated user's own filtered and paginated collection. */
@Service
public class CollectionService {
    private final TransactionLocks locks;
    private final CollectionRepository collections;

    public CollectionService(CollectionRepository collections, TransactionLocks locks) {
        this.collections = collections;
        this.locks = locks;
    }

    @Transactional(readOnly = true)
    public CardPage<CollectionItem> findOwnCollection(int authenticatedUserId, CardSearchCriteria criteria) {
        locks.catalogUse();
        long total = collections.count(authenticatedUserId, criteria);
        int totalPages = total == 0 ? 0 : Math.toIntExact((total + criteria.size() - 1) / criteria.size());
        return new CardPage<>(
                collections.findPage(authenticatedUserId, criteria),
                criteria.page(),
                criteria.size(),
                total,
                totalPages);
    }

    @Transactional(readOnly = true)
    public Optional<CollectionItem> findOwnCollectionItem(int authenticatedUserId, int cardId, int cardArtId) {
        locks.catalogUse();
        return collections.findItem(authenticatedUserId, cardId, cardArtId);
    }
}
