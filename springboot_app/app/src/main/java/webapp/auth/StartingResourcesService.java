package webapp.auth;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import webapp.deck.DeckEntry;
import webapp.deck.DeckService;
import webapp.locking.TransactionLocks;

/** Grants the fixed 45-power starting deck inside the registration transaction. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
class StartingResourcesService {
    // Expand the fixed list in groups of five, then promote the fifth group to round three.
    // Expansion and name identify catalog entries; PostgreSQL assigns card and artwork IDs.
    private static final List<StarterCard> CARDS = List.of(
            creature("CR01", "Explorer of the ruins", 1, 2, 2),
            creature("CR01", "Sentinel K-17", 1, 2, 1),
            creature("CR01", "Slaghound", 1, 2, 2),
            creature("CR02", "Ark Courier", 1, 1, 1),
            creature("CR02", "Ash Prior", 1, 1, 2),
            creature("CR02", "Rivet Scavenger", 1, 1, 1),
            creature("CR02", "Slag Larva", 1, 1, 1),
            creature("CR03", "Ashwing Moth", 1, 1, 2),
            creature("CR03", "Cable Skitter", 1, 1, 2),
            creature("CR03", "Eclipse Bellringer", 1, 1, 2),
            creature("CR03", "Tunnel Lookout", 1, 1, 2),
            creature("CR03", "Void Jelly", 1, 1, 2),
            creature("CR02", "Glassback Hound", 2, 2, 1),
            creature("CR02", "Vapor Keeper", 2, 2, 2),
            creature("CR02", "Void Cartographer", 2, 2, 1),
            creature("CR03", "Boiler Enforcer", 2, 2, 1),
            equipment("Bastion Rig", "RARE", 3),
            equipment("Breach Capacitor", "COMMON", 2),
            equipment("Overdrive Harness", "RARE", 3),
            equipment("Pulse Blade", "COMMON", 1),
            equipment("Recovery Armor", "COMMON", 1));

    private final JdbcClient jdbc;
    private final TransactionLocks locks;
    private final DeckService decks;

    StartingResourcesService(JdbcClient jdbc, TransactionLocks locks, DeckService decks) {
        this.jdbc = jdbc;
        this.locks = locks;
        this.decks = decks;
    }

    /** Grants all required copies and saves a fully validated, challengeable starting deck. */
    public void grant(int userId) {
        locks.catalogUse();
        locks.users(List.of(userId));
        jdbc.sql("INSERT INTO inventory (id_user, cobalt_shards) VALUES (:userId, 500)")
                .param("userId", userId).update();

        List<DeckEntry> entries = new ArrayList<>();
        int creatureIndex = 0;
        for (StarterCard template : CARDS) {
            CatalogCard card = resolve(template);
            jdbc.sql("""
                    INSERT INTO collections (id_user, id_card, id_card_art, owned_replica, tradable_replica)
                    VALUES (:userId, :cardId, :artId, :copies, 0)
                    """)
                    .param("userId", userId).param("cardId", card.id()).param("artId", card.artId())
                    .param("copies", template.copies()).update();
            for (int copy = 0; copy < template.copies(); copy++) {
                String destination = template.energy() == 0 ? "EQUIPMENT" : "ROUND" + (creatureIndex++ / 5 + 1);
                entries.add(new DeckEntry(card.id(), card.artId(), destination));
            }
        }

        // All five creatures from round five have power 2; move the displaced group to round five.
        for (int offset = 0; offset < 5; offset++) {
            DeckEntry roundThree = entries.get(10 + offset);
            DeckEntry roundFive = entries.get(20 + offset);
            entries.set(10 + offset, new DeckEntry(roundFive.cardId(), roundFive.cardArtId(), "ROUND3"));
            entries.set(20 + offset, new DeckEntry(roundThree.cardId(), roundThree.cardArtId(), "ROUND5"));
        }

        try {
            var deck = decks.createDeck(userId);
            decks.updateDeck(userId, deck.id(), entries, true, "Starting Deck");
        } catch (ResponseStatusException exception) {
            // Invalid server-owned starting content is a configuration failure, not a bad client request.
            if (exception.getStatusCode().value() != 400) throw exception;
            throw new IllegalStateException("The starting deck is invalid", exception);
        }
    }

    private CatalogCard resolve(StarterCard template) {
        var matches = jdbc.sql("""
                SELECT c.id, a.id_art, t.code AS type_code, r.code AS rarity_code, c.energy_cost, c.power
                FROM cards c
                JOIN card_types t ON t.id = c.id_type AND NOT t.is_deleted
                JOIN rarities r ON r.id = c.id_rarity AND NOT r.is_deleted
                JOIN expansions e ON e.id = c.id_expansion AND NOT e.is_deleted
                JOIN factions f ON f.id = c.id_faction AND NOT f.is_deleted
                JOIN cards_arts a ON a.id_card = c.id AND a.art_code = 'STANDARD'
                WHERE NOT c.is_deleted AND e.code = :expansion AND c.name = :name
                """)
                .param("expansion", template.expansion()).param("name", template.name())
                .query((row, rowNumber) -> new CatalogCard(row.getInt("id"), row.getInt("id_art"),
                        row.getString("type_code"), row.getString("rarity_code"),
                        (Integer) row.getObject("energy_cost"), (Integer) row.getObject("power")))
                .list();
        if (matches.size() != 1) {
            throw new IllegalStateException("A required starting card or Standard artwork is missing or ambiguous: "
                    + template.expansion() + "/" + template.name());
        }
        CatalogCard card = matches.getFirst();
        String type = template.energy() == 0 ? "EQUIPMENT" : "CREATURE";
        if (!type.equals(card.type()) || !template.rarity().equals(card.rarity())
                || !Objects.equals(template.energy(), card.energy()) || !Objects.equals(template.power(), card.power())) {
            throw new IllegalStateException("The starting card statistics have changed: "
                    + template.expansion() + "/" + template.name());
        }
        return card;
    }

    private static StarterCard creature(String expansion, String name, int energy, int power, int copies) {
        return new StarterCard(expansion, name, "COMMON", energy, power, copies);
    }

    private static StarterCard equipment(String name, String rarity, int power) {
        return new StarterCard("CR01", name, rarity, 0, power, 1);
    }

    private record StarterCard(String expansion, String name, String rarity, int energy, int power, int copies) {}

    private record CatalogCard(int id, int artId, String type, String rarity, Integer energy, Integer power) {}
}
