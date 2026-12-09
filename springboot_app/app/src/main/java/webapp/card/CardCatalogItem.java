package webapp.card;

import java.util.List;

import webapp.effect.CardEffectItem;

/** Catalog details and every artwork variant for one card. */
public record CardCatalogItem(
        int id,
        String name,
        CardReference faction,
        CardReference rarity,
        Integer energyCost,
        Integer attack,
        Integer defense,
        Integer power,
        CardReference type,
        CardReference expansion,
        List<CardArtwork> artworks,
        List<CardEffectItem> effects) {

    public CardCatalogItem {
        artworks = artworks == null ? List.of() : List.copyOf(artworks);
        effects = effects == null ? List.of() : List.copyOf(effects);
    }

    public CardCatalogItem(int id, String name, CardReference faction, CardReference rarity,
            Integer energyCost, Integer attack, Integer defense, Integer power, CardReference type,
            CardReference expansion, List<CardArtwork> artworks) {
        this(id, name, faction, rarity, energyCost, attack, defense, power, type, expansion, artworks, List.of());
    }
}
