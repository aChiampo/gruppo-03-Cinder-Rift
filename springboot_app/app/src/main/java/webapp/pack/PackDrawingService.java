package webapp.pack;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import webapp.card.CardArtwork;
import webapp.pack.OpenPacksResponse.PulledCardView;
import static webapp.pack.PackConfigurationValidationService.rank;
import static webapp.pack.PackConfigurationValidationService.weight;

/** Draws one pack without persistence or transaction boundaries. */
@Service
public class PackDrawingService {
    private final PackDrawSource random;

    public PackDrawingService(PackDrawSource random) { this.random = random; }

    DrawResult openOnePack(PackOpeningConfiguration config, Integer counter) {
        int current = config.mercyEnabled() ? (counter == null ? config.threshold() : counter) : 0;
        if (config.mercyEnabled() && (current < 0 || current > config.threshold())) {
            throw PackOpeningFailure.invalidConfiguration("The mercy counter is outside its configured threshold.");
        }
        // A weighted guarantee selects the final slot's profile before this pack is drawn.
        boolean weightedPityDue = config.mercyEnabled() && config.mercySlot() != null && current <= 1;
        var cards = new ArrayList<PulledCardView>();
        for (int i = 0; i < config.slots().size(); i++) {
            var profile = weightedPityDue && i == config.slots().size() - 1
                    ? config.mercySlot() : config.slots().get(i);
            cards.add(drawCard(config, drawRarity(profile), i + 1));
        }
        if (!config.mercyEnabled()) return new DrawResult(List.copyOf(cards), null);
        boolean qualifies = cards.stream().anyMatch(c -> rank(c.rarity().code()) >= rank(config.mercyRarity().code()));
        int remaining = Math.max(current - 1, 0);
        if (config.mercySlot() == null && !qualifies && remaining == 0) {
            int last = cards.size();
            cards.set(last - 1, drawCard(config, config.mercyRarity().id(), last));
            qualifies = true;
        }
        return new DrawResult(List.copyOf(cards), qualifies ? config.threshold() : remaining);
    }

    private int drawRarity(SlotPullType profile) {
        int roll = random.nextInt(1_000_000);
        int sum = 0;
        for (var rate : profile.pullRates()) {
            sum += weight(rate.probability());
            if (roll < sum) return rate.rarityId();
        }
        throw PackOpeningFailure.invalidConfiguration("Invalid slot probability distribution.");
    }

    private PulledCardView drawCard(PackOpeningConfiguration config, int rarity, int slot) {
        var pool = config.cardsByRarity().get(rarity);
        if (pool == null || pool.isEmpty()) throw PackOpeningFailure.invalidConfiguration("No eligible cards for the drawn rarity.");
        var card = pool.get(random.nextInt(pool.size()));
        var rates = config.artwork();
        int roll = random.nextInt(1_000_000);
        int sum = 0;
        String code = null;
        var weights = List.of(rates.standard(), rates.extendedArt(), rates.fullArt(), rates.alternateArt());
        var codes = List.of("STANDARD", "EXTENDED_ART", "FULL_ART", "ALTERNATE_ART");
        for (int i = 0; i < codes.size(); i++) {
            sum += weight(weights.get(i));
            if (roll < sum) { code = codes.get(i); break; }
        }
        if (code == null) throw PackOpeningFailure.invalidConfiguration("Invalid artwork probability distribution.");
        final String selected = code;
        CardArtwork art = card.artworks().stream().filter(a -> a.artCode().equals(selected)).findFirst()
                .orElseGet(() -> card.artworks().stream().filter(a -> a.artCode().equals("STANDARD")).findFirst()
                        .orElseThrow(() -> PackOpeningFailure.invalidConfiguration("STANDARD artwork is unavailable.")));
        return new PulledCardView(slot, card.id(), art.cardArtId(), art.artCode(), card.name(), card.rarity(), art.imageUrl());
    }

    record DrawResult(List<PulledCardView> cards, Integer nextMercy) { }
}
