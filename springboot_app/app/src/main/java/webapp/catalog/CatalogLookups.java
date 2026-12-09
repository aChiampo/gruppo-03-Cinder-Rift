package webapp.catalog;

import java.util.List;

import webapp.card.CardReference;

public record CatalogLookups(
        List<CardReference> factions,
        List<CardReference> types,
        List<CardReference> rarities,
        List<CardReference> expansions) {
}
