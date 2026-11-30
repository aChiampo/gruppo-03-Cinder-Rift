package webapp.economy;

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
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
class CreditServiceDatabaseTests {
    @Autowired private DataSource dataSource;
    private Connection connection;
    private String schema;
    private String originalSchema;
    private JdbcClient jdbc;
    private TransactionTemplate transaction;
    private CreditService credits;
    private int userId;

    @BeforeEach
    void setUp() throws Exception {
        schema = "battle_credit_test_" + UUID.randomUUID().toString().replace("-", "");
        connection = dataSource.getConnection();
        originalSchema = connection.getSchema();
        try (var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + schema);
        }
        Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();
        connection.setSchema(schema);
        var source = new SingleConnectionDataSource(connection, true);
        jdbc = JdbcClient.create(source);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        credits = new CreditService(jdbc);
        userId = jdbc.sql("SELECT min(id) FROM users").query(Integer.class).single();
        jdbc.sql("UPDATE inventory SET cobalt_shards = 50, rift_cores = 7, scraps = 9 WHERE id_user = :user")
                .param("user", userId).update();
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
    void creditsOnlyCobaltShardsAndDoesNotExcludeAdminAccounts() {
        jdbc.sql("UPDATE users SET id_role = (SELECT id FROM roles WHERE code = 'ADMIN') WHERE id = :user")
                .param("user", userId).update();

        var result = transaction.execute(status -> credits.creditScaglie(userId, 35));

        assertThat(result.cobaltShards()).isEqualTo(85);
        assertThat(jdbc.sql("SELECT rift_cores FROM inventory WHERE id_user = :user")
                .param("user", userId).query(Integer.class).single()).isEqualTo(7);
        assertThat(jdbc.sql("SELECT scraps FROM inventory WHERE id_user = :user")
                .param("user", userId).query(Integer.class).single()).isEqualTo(9);
    }

    @Test
    void rejectsMissingUsersAndInventories() {
        assertThatThrownBy(() -> transaction.execute(status -> credits.creditScaglie(Integer.MAX_VALUE, 10)))
                .isInstanceOf(EconomyFailure.class)
                .extracting(failure -> ((EconomyFailure) failure).code()).isEqualTo("FORBIDDEN");

        int userWithoutInventory = createUser();
        assertThatThrownBy(() -> transaction.execute(
                status -> credits.creditScaglie(userWithoutInventory, 10)))
                .isInstanceOf(EconomyFailure.class)
                .extracting(failure -> ((EconomyFailure) failure).code()).isEqualTo("INTERNAL_ERROR");
    }

    @Test
    void rejectsOverflowWithoutChangingTheBalance() {
        jdbc.sql("UPDATE inventory SET cobalt_shards = :max WHERE id_user = :user")
                .param("max", Integer.MAX_VALUE).param("user", userId).update();

        assertThatThrownBy(() -> transaction.execute(status -> credits.creditScaglie(userId, 1)))
                .isInstanceOf(ArithmeticException.class);
        assertThat(jdbc.sql("SELECT cobalt_shards FROM inventory WHERE id_user = :user")
                .param("user", userId).query(Integer.class).single()).isEqualTo(Integer.MAX_VALUE);
    }

    private int createUser() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        return jdbc.sql("""
                INSERT INTO users (nickname, email, hash_password, id_role)
                SELECT :nickname, :email, hash_password, id_role FROM users WHERE id = :user
                RETURNING id
                """).param("nickname", "credit-" + suffix).param("email", suffix + "@example.invalid")
                .param("user", userId).query(Integer.class).single();
    }
}
