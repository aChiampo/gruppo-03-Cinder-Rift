package webapp.auth;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
class StartingResourcesDatabaseTests {
    @Autowired private JdbcClient jdbc;
    @Autowired private AuthenticationService authentication;
    @Autowired private PlatformTransactionManager transactions;

    @Test
    @Transactional
    void registrationGrantsTheStartingBalanceAndTwentyStandardUntradableCopies() {
        int userId = register(uniqueName()).user().id();
        assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :id")
                .param("id", userId).query(Integer.class).single()).isEqualTo(500);
        assertThat(jdbc.sql("SELECT rift_cores + scraps FROM inventory WHERE id_user = :id")
                .param("id", userId).query(Integer.class).single()).isZero();
        assertThat(quantity(userId, "true")).isEqualTo(20);
        assertThat(quantity(userId, "t.code = 'EQUIPMENT' AND e.code = 'CR01' AND x.owned_replica = 1"))
                .isEqualTo(5);
        assertThat(quantity(userId, "t.code = 'CREATURE' AND r.code = 'COMMON' AND c.energy_cost = 1"))
                .isEqualTo(15);
        assertThat(quantity(userId, "a.art_code <> 'STANDARD' OR x.tradable_replica <> 0 OR c.is_deleted OR x.owned_replica <> 1")).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM refresh_tokens WHERE id_user = :id")
                .param("id", userId).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    @Transactional
    void creatureDrawsAreDistinctExcludeDeletedCardsAndIncludeAllExpansions() {
        var eligible = jdbc.sql("""
                SELECT c.id FROM cards c JOIN card_types t ON t.id = c.id_type
                JOIN rarities r ON r.id = c.id_rarity JOIN expansions e ON e.id = c.id_expansion
                WHERE t.code = 'CREATURE' AND r.code = 'COMMON' AND c.energy_cost = 1
                ORDER BY e.code DESC, c.id LIMIT 15
                """).query(Integer.class).list();
        jdbc.sql("""
                UPDATE cards SET is_deleted = true WHERE id NOT IN (:eligible)
                AND id_type = (SELECT id FROM card_types WHERE code = 'CREATURE')
                AND id_rarity = (SELECT id FROM rarities WHERE code = 'COMMON') AND energy_cost = 1
                """).param("eligible", eligible).update();
        jdbc.sql("UPDATE expansions SET is_active = false WHERE code = 'CR03'").update();
        int userId = register(uniqueName()).user().id();
        assertThat(jdbc.sql("""
                SELECT x.id_card FROM collections x JOIN cards c ON c.id = x.id_card
                JOIN card_types t ON t.id = c.id_type WHERE x.id_user = :user AND t.code = 'CREATURE'
                """).param("user", userId).query(Integer.class).list()).containsExactlyInAnyOrderElementsOf(eligible);
        assertThat(quantity(userId, "t.code = 'CREATURE' AND e.code = 'CR03'")).isPositive();
        assertThat(quantity(userId, "c.is_deleted OR x.owned_replica <> 1")).isZero();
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
        assertThat(quantity(userId, "true")).isEqualTo(20);
        assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :id")
                .param("id", userId).query(Integer.class).single()).isEqualTo(500);
    }

    @Test
    void missingCreaturePoolRollsBackAccountInventoryAndCards() {
        assertIncompleteCatalogRollsBack("UPDATE cards SET is_deleted = true WHERE id_type = "
                + "(SELECT id FROM card_types WHERE code = 'CREATURE')");
    }

    @Test
    void fewerThanFifteenDistinctCreaturesRollsBackRegistration() {
        assertIncompleteCatalogRollsBack("""
                UPDATE cards SET is_deleted = true
                WHERE id_type = (SELECT id FROM card_types WHERE code = 'CREATURE')
                AND id NOT IN (
                    SELECT c.id FROM cards c JOIN card_types t ON t.id = c.id_type
                    JOIN rarities r ON r.id = c.id_rarity
                    WHERE t.code = 'CREATURE' AND r.code = 'COMMON' AND c.energy_cost = 1
                    ORDER BY c.id LIMIT 14
                )
                """);
    }

    @Test
    void missingEquipmentRollsBackAccountInventoryAndCards() {
        assertIncompleteCatalogRollsBack("UPDATE cards SET is_deleted = true WHERE id_type = "
                + "(SELECT id FROM card_types WHERE code = 'EQUIPMENT') AND id_expansion = "
                + "(SELECT id FROM expansions WHERE code = 'CR01')");
    }

    private void assertIncompleteCatalogRollsBack(String catalogChange) {
        String name = uniqueName();
        int inventories = jdbc.sql("SELECT count(*) FROM inventory").query(Integer.class).single();
        int collections = jdbc.sql("SELECT count(*) FROM collections").query(Integer.class).single();
        assertThatThrownBy(() -> new TransactionTemplate(transactions).execute(status -> {
            jdbc.sql(catalogChange).update();
            return register(name);
        })).hasRootCauseInstanceOf(IllegalStateException.class).hasMessageContaining("The starting card pools are incomplete");
        assertThat(jdbc.sql("SELECT count(*) FROM users WHERE nickname = :name")
                .param("name", name).query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM inventory").query(Integer.class).single()).isEqualTo(inventories);
        assertThat(jdbc.sql("SELECT count(*) FROM collections").query(Integer.class).single()).isEqualTo(collections);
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
        return "starter_" + UUID.randomUUID().toString().replace("-", "");
    }
}
