package webapp.auth;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import webapp.deck.DeckService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
class StartingResourcesDatabaseTests {
    @Autowired private JdbcClient jdbc;
    @Autowired private AuthenticationService authentication;
    @Autowired private PlatformTransactionManager transactions;
    @Autowired private DeckService decks;

    private static final Map<String, Integer> EXPECTED_COPIES = Map.ofEntries(
            Map.entry("CR01/Explorer of the ruins", 2), Map.entry("CR01/Sentinel K-17", 1),
            Map.entry("CR01/Slaghound", 2), Map.entry("CR02/Ark Courier", 1), Map.entry("CR02/Ash Prior", 2),
            Map.entry("CR02/Rivet Scavenger", 1), Map.entry("CR02/Slag Larva", 1),
            Map.entry("CR03/Ashwing Moth", 2), Map.entry("CR03/Cable Skitter", 2),
            Map.entry("CR03/Eclipse Bellringer", 2), Map.entry("CR03/Tunnel Lookout", 2),
            Map.entry("CR03/Void Jelly", 2), Map.entry("CR02/Glassback Hound", 1),
            Map.entry("CR02/Vapor Keeper", 2), Map.entry("CR02/Void Cartographer", 1),
            Map.entry("CR03/Boiler Enforcer", 1), Map.entry("CR01/Bastion Rig", 1),
            Map.entry("CR01/Breach Capacitor", 1), Map.entry("CR01/Overdrive Harness", 1),
            Map.entry("CR01/Pulse Blade", 1), Map.entry("CR01/Recovery Armor", 1));

    @Test
    @Transactional
    void registrationGrantsTheStartingBalanceAndExactThirtyStandardUntradableCopies() {
        int userId = register(uniqueName()).user().id();
        assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :id")
                .param("id", userId).query(Integer.class).single()).isEqualTo(500);
        assertThat(jdbc.sql("SELECT rift_cores + scraps FROM inventory WHERE id_user = :id")
                .param("id", userId).query(Integer.class).single()).isZero();
        assertThat(ownedCopies(userId)).containsExactlyInAnyOrderEntriesOf(EXPECTED_COPIES);
        assertThat(quantity(userId, "true")).isEqualTo(30);
        assertThat(quantity(userId, "t.code = 'EQUIPMENT' AND e.code = 'CR01' AND x.owned_replica = 1"))
                .isEqualTo(5);
        assertThat(quantity(userId, "t.code = 'CREATURE' AND r.code = 'COMMON' AND c.energy_cost = 1"))
                .isEqualTo(20);
        assertThat(quantity(userId, "t.code = 'CREATURE' AND r.code = 'COMMON' AND c.energy_cost = 2"))
                .isEqualTo(5);
        assertThat(quantity(userId, "a.art_code <> 'STANDARD' OR x.tradable_replica <> 0 OR c.is_deleted")).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM refresh_tokens WHERE id_user = :id")
                .param("id", userId).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    @Transactional
    void everyNewUserReceivesTheSameFixedCardsIncludingInactiveExpansions() {
        jdbc.sql("UPDATE expansions SET is_active = false WHERE code = 'CR03'").update();
        int userId = register(uniqueName()).user().id();
        int otherUserId = register(uniqueName()).user().id();
        assertThat(ownedCopies(userId)).containsExactlyInAnyOrderEntriesOf(EXPECTED_COPIES);
        assertThat(ownedCopies(otherUserId)).containsExactlyInAnyOrderEntriesOf(EXPECTED_COPIES);
    }

    @Test
    @Transactional
    void registrationCreatesAValidStartingDeckWithTheStrongerFifthGroupPromotedToRoundThree() {
        int userId = register(uniqueName()).user().id();
        assertThat(decks.listDecks(userId)).singleElement().satisfies(deck -> {
            assertThat(deck.name()).isEqualTo("Starting Deck");
            assertThat(deck.challengeable()).isTrue();
            var validation = decks.validateDeck(userId, deck.id());
            assertThat(validation.valid()).isTrue();
            assertThat(validation.errors()).isEmpty();
            assertThat(validation.warnings()).isEmpty();
            assertThat(validation.summary().totalCards()).isEqualTo(30);
            assertThat(validation.summary().creatureCount()).isEqualTo(25);
            assertThat(validation.summary().equipmentCount()).isEqualTo(5);
            assertThat(validation.summary().cardCountByDestination()).containsOnly(
                    Map.entry("ROUND1", 5), Map.entry("ROUND2", 5), Map.entry("ROUND3", 5),
                    Map.entry("ROUND4", 5), Map.entry("ROUND5", 5), Map.entry("EQUIPMENT", 5));
        });
        var orderedCreatures = jdbc.sql("""
                SELECT dc.destination || ':' || e.code || '/' || c.name AS assigned_card
                FROM decks_cards dc JOIN decks d ON d.id = dc.id_deck
                JOIN cards c ON c.id = dc.id_card JOIN expansions e ON e.id = c.id_expansion
                JOIN card_types t ON t.id = c.id_type
                WHERE d.id_user = :user AND t.code = 'CREATURE' ORDER BY dc.id
                """).param("user", userId).query(String.class).list();
        assertThat(orderedCreatures).containsExactly(
                "ROUND1:CR01/Explorer of the ruins", "ROUND1:CR01/Explorer of the ruins",
                "ROUND1:CR01/Sentinel K-17", "ROUND1:CR01/Slaghound", "ROUND1:CR01/Slaghound",
                "ROUND2:CR02/Ark Courier", "ROUND2:CR02/Ash Prior", "ROUND2:CR02/Ash Prior",
                "ROUND2:CR02/Rivet Scavenger", "ROUND2:CR02/Slag Larva",
                "ROUND3:CR02/Glassback Hound", "ROUND3:CR02/Vapor Keeper", "ROUND3:CR02/Vapor Keeper",
                "ROUND3:CR02/Void Cartographer", "ROUND3:CR03/Boiler Enforcer",
                "ROUND4:CR03/Eclipse Bellringer", "ROUND4:CR03/Tunnel Lookout", "ROUND4:CR03/Tunnel Lookout",
                "ROUND4:CR03/Void Jelly", "ROUND4:CR03/Void Jelly",
                "ROUND5:CR03/Ashwing Moth", "ROUND5:CR03/Ashwing Moth", "ROUND5:CR03/Cable Skitter",
                "ROUND5:CR03/Cable Skitter", "ROUND5:CR03/Eclipse Bellringer");
        var roundPowers = jdbc.sql("""
                SELECT dc.destination, sum(c.power)::int AS power FROM decks_cards dc
                JOIN decks d ON d.id = dc.id_deck JOIN cards c ON c.id = dc.id_card
                WHERE d.id_user = :user GROUP BY dc.destination
                """).param("user", userId)
                .query((row, number) -> Map.entry(row.getString("destination"), row.getInt("power")))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        assertThat(roundPowers).containsOnly(Map.entry("ROUND1", 10), Map.entry("ROUND2", 5),
                Map.entry("ROUND3", 10), Map.entry("ROUND4", 5), Map.entry("ROUND5", 5), Map.entry("EQUIPMENT", 10));
        assertThat(roundPowers.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(45);
        var savedCopies = jdbc.sql("""
                SELECT e.code || '/' || c.name AS card, count(*)::int AS copies FROM decks_cards dc
                JOIN decks d ON d.id = dc.id_deck JOIN cards c ON c.id = dc.id_card
                JOIN expansions e ON e.id = c.id_expansion WHERE d.id_user = :user GROUP BY e.code, c.name
                """).param("user", userId)
                .query((row, number) -> Map.entry(row.getString("card"), row.getInt("copies")))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        assertThat(savedCopies).containsExactlyInAnyOrderEntriesOf(EXPECTED_COPIES);
    }

    @Test
    @Transactional
    void loginRefreshAndConflictingRegistrationDoNotGrantAgain() {
        String name = uniqueName();
        var session = register(name);
        int userId = session.user().id();
        authentication.login(name + "@example.invalid", "test-password");
        authentication.renew(session.refreshToken());
        assertThatThrownBy(() -> register(name)).isInstanceOf(ResponseStatusException.class);
        assertThat(quantity(userId, "true")).isEqualTo(30);
        assertThat(ownedCopies(userId)).containsExactlyInAnyOrderEntriesOf(EXPECTED_COPIES);
        assertThat(decks.listDecks(userId)).hasSize(1);
        assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :id")
                .param("id", userId).query(Integer.class).single()).isEqualTo(500);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "UPDATE cards SET is_deleted = true WHERE name = 'Rivet Scavenger'",
            "UPDATE cards SET is_deleted = true WHERE name = 'Bastion Rig'",
            "UPDATE cards SET name = 'Renamed starting card' WHERE name = 'Boiler Enforcer'",
            "UPDATE cards SET power = 2 WHERE name = 'Rivet Scavenger'",
            "UPDATE cards SET energy_cost = 2 WHERE name = 'Rivet Scavenger'",
            "UPDATE cards SET id_rarity = (SELECT id FROM rarities WHERE code = 'RARE') WHERE name = 'Vapor Keeper'",
            "UPDATE expansions SET is_deleted = true WHERE code = 'CR03'",
            "UPDATE factions SET is_deleted = true WHERE code = 'CYB'",
            "UPDATE card_types SET is_deleted = true WHERE code = 'EQUIPMENT'",
            "UPDATE rarities SET is_deleted = true WHERE code = 'COMMON'",
            "UPDATE cards_arts SET art_code = 'FULL_ART' WHERE id_card = (SELECT id FROM cards WHERE name = 'Rivet Scavenger')",
            "UPDATE round_configurations SET max_round_power = 9 WHERE round_name = 'ROUND3'"
    })
    void invalidStartingCatalogOrRoundConfigurationRollsBackTheEntireRegistration(String catalogChange) {
        String name = uniqueName();
        var before = rowCounts();
        assertThatThrownBy(() -> new TransactionTemplate(transactions).execute(status -> {
            jdbc.sql(catalogChange).update();
            return register(name);
        })).isInstanceOf(IllegalStateException.class).hasMessageContaining("starting");
        assertThat(jdbc.sql("SELECT count(*) FROM users WHERE nickname = :name")
                .param("name", name).query(Integer.class).single()).isZero();
        assertThat(rowCounts()).containsExactlyInAnyOrderEntriesOf(before);
    }

    private Map<String, Integer> rowCounts() {
        return List.of("inventory", "collections", "decks", "decks_cards", "refresh_tokens").stream()
                .collect(Collectors.toMap(table -> table,
                        table -> jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single()));
    }

    private Map<String, Integer> ownedCopies(int userId) {
        return jdbc.sql("""
                SELECT e.code || '/' || c.name AS card, x.owned_replica FROM collections x
                JOIN cards c ON c.id = x.id_card JOIN expansions e ON e.id = c.id_expansion
                WHERE x.id_user = :user
                """).param("user", userId)
                .query((row, number) -> Map.entry(row.getString("card"), row.getInt("owned_replica")))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private AuthenticationService.IssuedSession register(String name) {
        return authentication.register(name, name + "@example.invalid", "test-password");
    }

    private int quantity(int userId, String criteria) {
        return jdbc.sql("""
                SELECT COALESCE(sum(x.owned_replica), 0)::int FROM collections x
                JOIN cards c ON c.id = x.id_card JOIN card_types t ON t.id = c.id_type
                JOIN rarities r ON r.id = c.id_rarity JOIN expansions e ON e.id = c.id_expansion
                JOIN cards_arts a ON a.id_art = x.id_card_art WHERE x.id_user = :id AND
                """ + "(" + criteria + ")").param("id", userId).query(Integer.class).single();
    }

    private static String uniqueName() {
        return "starting_" + UUID.randomUUID().toString().replace("-", "");
    }
}
