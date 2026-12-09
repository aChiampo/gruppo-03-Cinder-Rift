package webapp.card;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Uses actual commits and rollback in the dedicated PostgreSQL test database. */
@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-",
        "app.security.password-reset-token-cleanup-cron=-"})
class CardImportDatabaseTests {
    @Autowired private WebApplicationContext context;
    @Autowired private JdbcClient jdbc;
    private MockMvc mvc;
    private String prefix;
    private static final String PATH = "/api/admin/cards/import";
    private static final String HEADER = String.join(",", CardCsvReader.HEADER) + "\n";

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        prefix = "Csv-" + UUID.randomUUID() + "-";
    }

    @AfterEach
    void cleanUp() {
        jdbc.sql("DELETE FROM cards_arts WHERE id_card IN (SELECT id FROM cards WHERE name LIKE :prefix)")
                .param("prefix", prefix + "%").update();
        jdbc.sql("DELETE FROM cards WHERE name LIKE :prefix").param("prefix", prefix + "%").update();
    }

    @Test
    void commitsNewCardsWithAllFieldsAndArtworkAndReturnsOrderedIds() throws Exception {
        int type = reference("card_types");
        int rarity = reference("rarities");
        int faction = reference("factions");
        int expansion = reference("expansions");
        String csv = HEADER + prefix + "Scout,\"Text, with comma\"," + type + ",2,3," + rarity + ",4,5,"
                + faction + "," + expansion + ",/" + prefix + "s,/" + prefix + "e,/" + prefix + "f,/" + prefix + "a\n"
                + blankCard("Second");
        long collections = count("collections");
        long decks = count("decks_cards");
        var response = mvc.perform(multipart(PATH).file(file(csv)).with(user("admin").roles("ADMIN")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.importedCount").value(2))
                .andExpect(jsonPath("$.cardIds.length()").value(2)).andReturn().getResponse();
        var ids = JsonMapper.builder().build().readTree(response.getContentAsString()).path("cardIds");
        int id = ids.get(0).asInt();
        var card = jdbc.sql("SELECT * FROM cards WHERE id = :id").param("id", id).query().singleRow();
        assertThat(card).containsEntry("name", prefix + "Scout").containsEntry("description", "Text, with comma")
                .containsEntry("id_type", type).containsEntry("id_rarity", rarity)
                .containsEntry("id_faction", faction).containsEntry("id_expansion", expansion)
                .containsEntry("energy_cost", 2).containsEntry("power", 3)
                .containsEntry("value_atk", 4).containsEntry("value_def", 5).containsEntry("is_deleted", false);
        mvc.perform(get("/api/cards/{id}", id).with(user("player").roles("USER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.artworks.length()").value(4));
        assertThat(jdbc.sql("SELECT name FROM cards WHERE id = :id").param("id", ids.get(1).asInt())
                .query(String.class).single()).isEqualTo(prefix + "Second");
        assertThat(count("collections")).isEqualTo(collections);
        assertThat(count("decks_cards")).isEqualTo(decks);
    }

    @Test
    void validatesEveryReferenceBeforeSavingAnyCard() throws Exception {
        mvc.perform(multipart(PATH).file(file(HEADER + blankCard("Valid") + "\n"
                        + prefix + "Invalid,,2147483647,,,,,,,,,,,"))
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isBadRequest()).andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.record").value(3)).andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("typeId")));
        assertNoImportedCards();
    }

    @Test
    void refusesUnknownAndDeletedCatalogReferences() throws Exception {
        for (String table : new String[]{"card_types", "rarities", "factions", "expansions"}) {
            int id = jdbc.sql("INSERT INTO " + table + " (code, name, is_deleted) VALUES (:code, :code, true) RETURNING id")
                    .param("code", prefix + table).query(Integer.class).single();
            try {
                String[] fields = new String[14];
                java.util.Arrays.fill(fields, "");
                fields[0] = prefix + "Invalid";
                fields[switch (table) { case "card_types" -> 2; case "rarities" -> 5; case "factions" -> 8; default -> 9; }] = "" + id;
                mvc.perform(multipart(PATH).file(file(HEADER + String.join(",", fields)))
                                .with(user("admin").roles("ADMIN")))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.record").value(2));
                assertNoImportedCards();
            } finally {
                jdbc.sql("DELETE FROM " + table + " WHERE id = :id").param("id", id).update();
            }
        }
    }

    @Test
    void rejectsExistingUrlEvenOnDeletedCardWithoutSavingOtherRows() throws Exception {
        String csv = HEADER + prefix + "Existing,,,,,,,,,,/" + prefix + "image,,,";
        var result = mvc.perform(multipart(PATH).file(file(csv)).with(user("admin").roles("ADMIN")))
                .andExpect(status().isCreated()).andReturn().getResponse();
        int id = JsonMapper.builder().build().readTree(result.getContentAsString()).path("cardIds").get(0).asInt();
        jdbc.sql("UPDATE cards SET is_deleted = true WHERE id = :id").param("id", id).update();
        mvc.perform(multipart(PATH).file(file(HEADER + blankCard("BeforeConflict") + "\n"
                        + prefix + "Conflict,,,,,,,,,,/" + prefix + "image,,,"))
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.record").value(3));
        assertThat(jdbc.sql("SELECT count(*) FROM cards WHERE name LIKE :prefix")
                .param("prefix", prefix + "%").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void rollsBackEarlierCardsAndArtworksWhenLaterDatabaseWriteFails() throws Exception {
        // A temporary trigger forces a real failure after the first row and artwork were written.
        jdbc.sql("""
                CREATE FUNCTION csv_import_test_failure() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    IF NEW.name LIKE 'Csv-%-FailWrite' THEN
                        RAISE EXCEPTION 'Injected import constraint failure' USING ERRCODE = '23514';
                    END IF;
                    RETURN NEW;
                END $$
                """).update();
        try {
            jdbc.sql("CREATE TRIGGER csv_import_test_failure BEFORE INSERT ON cards FOR EACH ROW EXECUTE FUNCTION csv_import_test_failure()")
                    .update();
            try {
                mvc.perform(multipart(PATH).file(file(HEADER + blankCard("FirstWrite") + "\n" + blankCard("FailWrite")))
                                .with(user("admin").roles("ADMIN")))
                        .andExpect(status().isConflict()).andExpect(jsonPath("$.record").value(3));
                assertNoImportedCards();
                assertThat(jdbc.sql("SELECT count(*) FROM cards_arts a LEFT JOIN cards c ON c.id = a.id_card WHERE c.id IS NULL")
                        .query(Long.class).single()).isZero();
            } finally {
                jdbc.sql("DROP TRIGGER csv_import_test_failure ON cards").update();
            }
        } finally {
            jdbc.sql("DROP FUNCTION csv_import_test_failure()").update();
        }
    }

    @Test
    void repeatedSuccessfulUploadsCreateNewIds() throws Exception {
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(multipart(PATH).file(file(HEADER + blankCard("Repeated"))).with(user("admin").roles("ADMIN")))
                    .andExpect(status().isCreated());
        }
        assertThat(jdbc.sql("SELECT count(DISTINCT id) FROM cards WHERE name LIKE :prefix")
                .param("prefix", prefix + "%").query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void enforcesAdminRoleAndRequiresAuthentication() throws Exception {
        mvc.perform(multipart(PATH).file(file(HEADER + blankCard("Anonymous"))))
                .andExpect(status().isUnauthorized());
        mvc.perform(multipart(PATH).file(file(HEADER + blankCard("User"))).with(user("player").roles("USER")))
                .andExpect(status().isForbidden());
        assertNoImportedCards();
    }

    @Test
    void rejectsMissingWrongEmptyAndOversizeFilesAndWrongContentType() throws Exception {
        mvc.perform(multipart(PATH).with(user("admin").roles("ADMIN"))).andExpect(status().isBadRequest());
        mvc.perform(multipart(PATH).file(new MockMultipartFile("other", "cards.csv", "text/csv", new byte[0]))
                .with(user("admin").roles("ADMIN"))).andExpect(status().isBadRequest());
        mvc.perform(multipart(PATH).file(file(HEADER)).with(user("admin").roles("ADMIN")))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(PATH).file(new MockMultipartFile("file", "cards.csv", "text/csv",
                        new byte[CardCsvReader.MAX_BYTES + 1])).with(user("admin").roles("ADMIN")))
                .andExpect(status().isPayloadTooLarge());
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("{}")
                .with(user("admin").roles("ADMIN"))).andExpect(status().isUnsupportedMediaType());
        assertNoImportedCards();
    }

    @Test
    void catalogContentionReturns503WithoutWriting() throws Exception {
        try (var connection = context.getBean(javax.sql.DataSource.class).getConnection()) {
            connection.setAutoCommit(false);
            try {
                connection.createStatement().execute("SELECT pg_advisory_xact_lock(1806, 0)");
                mvc.perform(multipart(PATH).file(file(HEADER + blankCard("Busy"))).with(user("admin").roles("ADMIN")))
                        .andExpect(status().isServiceUnavailable());
                assertNoImportedCards();
            } finally {
                connection.rollback();
            }
        }
    }

    private String blankCard(String name) { return prefix + name + ",,,,,,,,,,,,,"; }
    private MockMultipartFile file(String csv) {
        return new MockMultipartFile("file", "cards.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
    }
    private int reference(String table) {
        return jdbc.sql("SELECT id FROM " + table + " WHERE NOT is_deleted ORDER BY id LIMIT 1").query(Integer.class).single();
    }
    private long count(String table) { return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single(); }
    private void assertNoImportedCards() {
        assertThat(jdbc.sql("SELECT count(*) FROM cards WHERE name LIKE :prefix")
                .param("prefix", prefix + "%").query(Long.class).single()).isZero();
    }
}
