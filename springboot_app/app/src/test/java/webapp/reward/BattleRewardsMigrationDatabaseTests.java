package webapp.reward;

import java.sql.Connection;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
class BattleRewardsMigrationDatabaseTests {
    @Autowired private DataSource dataSource;
    private Connection connection;
    private String schema;
    private String originalSchema;
    private JdbcClient jdbc;

    @BeforeEach
    void setUp() throws Exception {
        schema = "battle_rewards_test_" + UUID.randomUUID().toString().replace("-", "");
        connection = dataSource.getConnection();
        originalSchema = connection.getSchema();
        try (var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
        }
        connection.setSchema(schema);
        jdbc = JdbcClient.create(new SingleConnectionDataSource(connection, true));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (connection != null) {
            try {
                connection.setSchema(originalSchema);
                try (var statement = connection.createStatement()) {
                    statement.execute("DROP SCHEMA " + schema + " CASCADE");
                }
            } finally {
                connection.close();
            }
        }
    }

    @Test
    void createsUniqueLedgerAndCascadesRowsOnUserAndBattleRemoval() {
        var flyway = Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(15);

        int existingUser = jdbc.sql("SELECT min(id) FROM users").query(Integer.class).single();
        int deletedAsPlayerA = createUser(existingUser);
        int playerAMatch = createBattle(deletedAsPlayerA, existingUser);
        insertReward(playerAMatch, deletedAsPlayerA);
        assertThatThrownBy(() -> insertReward(playerAMatch, deletedAsPlayerA))
                .hasMessageContaining("battle_rewards_battle_user_resource_uk");
        jdbc.sql("DELETE FROM users WHERE id = :user").param("user", deletedAsPlayerA).update();
        assertThat(count("battle_history", playerAMatch)).isZero();
        assertThat(count("battle_rewards", playerAMatch)).isZero();

        int deletedAsPlayerB = createUser(existingUser);
        int retainedMatch = createBattle(existingUser, deletedAsPlayerB);
        insertReward(retainedMatch, deletedAsPlayerB);
        jdbc.sql("DELETE FROM users WHERE id = :user").param("user", deletedAsPlayerB).update();
        assertThat(jdbc.sql("SELECT player_b_id IS NULL FROM battle_history WHERE id = :battle")
                .param("battle", retainedMatch).query(Boolean.class).single()).isTrue();
        assertThat(count("battle_rewards", retainedMatch)).isZero();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    private int createUser(int templateUser) {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        return jdbc.sql("""
                INSERT INTO users (nickname, email, hash_password, id_role)
                SELECT :nickname, :email, hash_password, id_role FROM users WHERE id = :template
                RETURNING id
                """).param("nickname", "reward-" + suffix).param("email", suffix + "@example.invalid")
                .param("template", templateUser).query(Integer.class).single();
    }

    private int createBattle(int playerA, int playerB) {
        return jdbc.sql("""
                INSERT INTO battle_history (mode, player_a_id, player_b_id, outcome, deck_a_snapshot, battle_log)
                VALUES ('RANKED', :playerA, :playerB, 'DRAW', '{}'::jsonb, '[]'::jsonb)
                RETURNING id
                """).param("playerA", playerA).param("playerB", playerB).query(Integer.class).single();
    }

    private void insertReward(int battleId, int userId) {
        jdbc.sql("""
                INSERT INTO battle_rewards (battle_history_id, user_id, policy_code, resource_type, amount)
                VALUES (:battle, :user, 'RANKED_PVP', 'COBALT_SHARDS', 10)
                """).param("battle", battleId).param("user", userId).update();
    }

    private int count(String table, int battleId) {
        return jdbc.sql("SELECT count(*) FROM " + table + " WHERE "
                + ("battle_rewards".equals(table) ? "battle_history_id" : "id") + " = :battle")
                .param("battle", battleId).query(Integer.class).single();
    }
}
