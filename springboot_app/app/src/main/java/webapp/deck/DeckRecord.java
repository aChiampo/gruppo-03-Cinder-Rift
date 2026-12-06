package webapp.deck;

/** Deck metadata returned by an ownership-scoped query. */
public record DeckRecord(int id, int userId, String name, boolean challengeable) {
}
