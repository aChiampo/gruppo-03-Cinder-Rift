package webapp.catalog;

import java.time.LocalDate;

import webapp.card.CardReference;

public record ExpansionItem(
        int id,
        String code,
        String name,
        LocalDate releasedAt,
        Boolean isActive,
        String urlExpansionIcon) {

    public CardReference reference() {
        return new CardReference(id, code, name);
    }
}
