package webapp.collection;

import java.util.Optional;

import webapp.card.CardPage;
import webapp.card.CardSearchCriteria;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import webapp.deck.CardArtworkKey;
import webapp.economy.EconomyFailure;
import webapp.economy.ReservationValidationService;
import webapp.locking.TransactionLocks;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Provides an authenticated user's own filtered and paginated collection. */
@Service
public class CollectionService {
    private final TransactionLocks locks;
    private final CollectionRepository collections;
    private final ReservationValidationService reservations;

    public CollectionService(CollectionRepository collections, TransactionLocks locks,
            ReservationValidationService reservations) {
        this.collections = collections;
        this.locks = locks;
        this.reservations = reservations;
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

    /** The stable owner lock serializes changes with reservations, transfers and account deletion. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CollectionItem updateTradableReplica(int authenticatedUserId, int cardId, int cardArtId, int quantity) {
        var users = java.util.List.of(authenticatedUserId);
        locks.catalogUse();
        var locked = locks.users(users);
        if (!locked.contains(authenticatedUserId) || !collections.isActiveOwner(authenticatedUserId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The account is no longer active.");
        }
        locks.inventories(users);
        locks.collections(users);
        var item = collections.findItem(authenticatedUserId, cardId, cardArtId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Collection item not found"));
        if (quantity < 0 || quantity > item.ownedReplica()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "tradableReplica must be between zero and ownedReplica.");
        }
        var available = reservations.validate(authenticatedUserId, locks.cutoff());
        long reserved = available.reservations().copies(new CardArtworkKey(cardId, cardArtId));
        if (quantity < reserved) {
            throw new EconomyFailure(409, "TRADABLE_COPIES_RESERVED", "Active trades reserve more copies than the requested quantity.");
        }
        if (collections.updateTradableReplica(authenticatedUserId, cardId, cardArtId, quantity) != 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Collection item not found");
        }
        return collections.findItem(authenticatedUserId, cardId, cardArtId).orElseThrow();
    }
}
