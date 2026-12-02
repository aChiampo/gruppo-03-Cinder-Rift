package webapp.economy;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import webapp.deck.CardArtworkKey;

/** Validation for future hold/collection writers, after ordered user/resource locks. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ReservationValidationService {
    private final JdbcClient jdbc;
    private final ReservationReader reader;

    public ReservationValidationService(JdbcClient jdbc, ReservationReader reader) {
        this.jdbc = jdbc;
        this.reader = reader;
    }

    /** Returns net trade availability without changing balances, flags or reservations. */
    public Availability validate(int userId, OffsetDateTime cutoff) {
        var holds = reader.read(userId, cutoff);
        int balance = jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :user")
                .param("user", userId).query(Integer.class).optional().orElseThrow(() ->
                        new EconomyFailure(500, "INTERNAL_ERROR", "The user's inventory is unavailable."));
        requireCovered(balance, holds.scaglie());
        var available = new HashMap<CardArtworkKey, Long>();
        jdbc.sql("SELECT id_card, id_card_art, owned_replica, tradable_replica FROM collections WHERE id_user = :user")
                .param("user", userId).query((r, i) -> {
                    var key = new CardArtworkKey(r.getInt("id_card"), r.getInt("id_card_art"));
                    int owned = r.getInt("owned_replica");
                    int tradable = r.getInt("tradable_replica");
                    if (owned <= 0 || tradable < 0 || tradable > owned) throw ReservationReader.invalid();
                    requireCovered(tradable, holds.copies(key));
                    available.put(key, tradable - holds.copies(key));
                    return key;
                }).list();
        if (!available.keySet().containsAll(holds.cards().keySet())) throw ReservationReader.invalid();
        return new Availability(balance - holds.scaglie(), available, holds);
    }

    /** Ordinary reductions must leave all live holds covered, including absent collection rows. */
    public void requireCovered(long remaining, long reserved) {
        if (remaining < 0 || remaining > Integer.MAX_VALUE || reserved < 0 || remaining < reserved) throw ReservationReader.invalid();
    }

    /** Checks a new outgoing reservation against a freshly validated, still locked availability. */
    public void requireAvailable(Availability available, long scaglie, Map<CardArtworkKey, Integer> cards) {
        if (scaglie < 0 || scaglie > Integer.MAX_VALUE || cards == null || cards.size() > 30) throw invalidOffer();
        for (var entry : cards.entrySet()) {
            var key = entry.getKey();
            var quantity = entry.getValue();
            if (key == null || key.cardId() <= 0 || key.cardArtId() <= 0
                    || quantity == null || quantity < 1 || quantity > 99) throw invalidOffer();
        }
        if (scaglie > available.scaglie()) {
            throw new EconomyFailure(409, "INSUFFICIENT_SCAGLIE", "Not enough available Scaglie.");
        }
        for (var entry : cards.entrySet()) {
            if (entry.getValue() > available.copies(entry.getKey())) {
                throw new EconomyFailure(409, "INSUFFICIENT_TRADABLE_COPIES", "Not enough available tradable copies.");
            }
        }
    }

    private static EconomyFailure invalidOffer() {
        return new EconomyFailure(422, "VALIDATION_FAILED", "The outgoing reservation is outside the offer limits.");
    }

    public record Availability(long scaglie, Map<CardArtworkKey, Long> tradableCopies,
                               ReservationReader.Reservations reservations) {
        public Availability { tradableCopies = Map.copyOf(tradableCopies); }
        public long copies(CardArtworkKey key) { return tradableCopies.getOrDefault(key, 0L); }
    }
}
