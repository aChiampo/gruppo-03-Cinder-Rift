package webapp.catalog;

import webapp.card.CardReference;

public record RarityItem(int id, String code, String name, Integer orderIndex) {

    public CardReference reference() {
        return new CardReference(id, code, name);
    }
}
