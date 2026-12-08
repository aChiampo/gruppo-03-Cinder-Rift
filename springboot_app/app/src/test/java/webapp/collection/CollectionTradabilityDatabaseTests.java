package webapp.collection;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import webapp.trade.AnnouncementService;
import webapp.trade.NegotiationService;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Committed writes, real JWT ownership checks and the shared PostgreSQL reservation protocol. */
@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-", "app.security.password-reset-token-cleanup-cron=-"})
class CollectionTradabilityDatabaseTests {
    @Autowired AnnouncementService announcements;
    @Autowired NegotiationService negotiations;
    @Autowired CollectionService collections;
    @Autowired JdbcClient jdbc;
    @Autowired DataSource dataSource;
    @Autowired JsonMapper json;
    @Autowired WebApplicationContext context;
    final List<Integer> ids = new ArrayList<>();
    Session owner, other;
    MockMvc mvc;
    int card, art, otherCard, otherArt;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        owner = register(); other = register();
        var variants = jdbc.sql("SELECT id_card, id_art FROM cards_arts ORDER BY id_card, id_art LIMIT 2")
                .query((r, i) -> new int[]{r.getInt(1), r.getInt(2)}).list();
        card = variants.get(0)[0]; art = variants.get(0)[1];
        otherCard = variants.get(1)[0]; otherArt = variants.get(1)[1];
        jdbc.sql("DELETE FROM collections WHERE id_user IN (:ids)").param("ids", ids).update();
        own(owner.id(), card, art, 5);
        own(other.id(), otherCard, otherArt, 4);
    }

    @AfterEach
    void cleanUp() {
        if (ids.isEmpty()) return;
        jdbc.sql("DELETE FROM current_negotiations WHERE publisher_id IN (:ids) OR responder_id IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM original_announces WHERE publisher_id IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM trades_completed WHERE publisher_id IN (:ids) OR responder_id IN (:ids)").param("ids", ids).update();
        for (String table : List.of("decks", "collections", "refresh_tokens", "password_reset_tokens", "inventory")) {
            jdbc.sql("DELETE FROM " + table + " WHERE id_user IN (:ids)").param("ids", ids).update();
        }
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", ids).update();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 5})
    void ownerSetsQuantityWithoutChangingOwnership(int quantity) throws Exception {
        update(owner, quantity).andExpect(status().isOk())
                .andExpect(jsonPath("$.cardId").value(card)).andExpect(jsonPath("$.cardArtId").value(art))
                .andExpect(jsonPath("$.ownedReplica").value(5)).andExpect(jsonPath("$.tradableReplica").value(quantity));
        assertCounts(owner.id(), 5, quantity);
        mvc.perform(get(path()).header("Authorization", bearer(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.tradableReplica").value(quantity));
    }

    @Test
    void anotherUserCannotChangeTheOwnersVariantOrChooseItsOwner() throws Exception {
        update(other, 1).andExpect(status().isNotFound());
        mvc.perform(patch("/api/users/" + owner.id() + "/collections/" + card + "/" + art)
                .header("Authorization", bearer(other)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tradableReplica\":1}")).andExpect(status().isNotFound());
        mvc.perform(patch(path()).header("Authorization", bearer(other)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tradableReplica\":1,\"userId\":" + owner.id() + "}"))
                .andExpect(status().isBadRequest());
        assertCounts(owner.id(), 5, 0);
    }

    @Test
    void ownersOfTheSameVariantUpdateOnlyTheirOwnRow() throws Exception {
        own(other.id(), card, art, 2);
        update(other, 2).andExpect(status().isOk()).andExpect(jsonPath("$.ownedReplica").value(2));
        assertCounts(other.id(), 2, 2);
        assertCounts(owner.id(), 5, 0);
    }

    @Test
    void adminCanEditOnlyTheirOwnCollectionWithoutAnOwnershipOverride() throws Exception {
        jdbc.sql("UPDATE users SET id_role = (SELECT id FROM roles WHERE code = 'ADMIN') WHERE id IN (:ids)")
                .param("ids", ids).update();
        update(owner, 3).andExpect(status().isOk());
        update(other, 1).andExpect(status().isNotFound());
        assertCounts(owner.id(), 5, 3);
    }

    @Test
    void missingOrInvalidBearerIsRejected() throws Exception {
        mvc.perform(patch(path()).contentType(MediaType.APPLICATION_JSON).content("{\"tradableReplica\":1}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch(path()).header("Authorization", "Bearer invalid").contentType(MediaType.APPLICATION_JSON)
                .content("{\"tradableReplica\":1}")).andExpect(status().isUnauthorized());
        assertCounts(owner.id(), 5, 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "null", "[]", "{", "{\"tradableReplica\":null}", "{\"tradableReplica\":\"1\"}",
            "{\"tradableReplica\":1.5}", "{\"tradableReplica\":true}", "{\"tradableReplica\":1,\"ownedReplica\":100}",
            "{\"tradableReplica\":1,\"cardId\":1}"})
    void malformedOrAdditionalFieldsCannotChangeCollection(String body) throws Exception {
        mvc.perform(patch(path()).header("Authorization", bearer(owner)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        assertCounts(owner.id(), 5, 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "6", "2147483648"})
    void outOfRangeQuantityIsRejectedWithoutWriting(String quantity) throws Exception {
        mvc.perform(patch(path()).header("Authorization", bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tradableReplica\":" + quantity + "}")).andExpect(status().isUnprocessableEntity());
        assertCounts(owner.id(), 5, 0);
    }

    @Test
    void missingVariantAndMismatchedArtworkCannotCreateOwnership() throws Exception {
        for (String target : List.of("/api/users/me/collections/" + otherCard + "/" + otherArt,
                "/api/users/me/collections/" + card + "/" + otherArt, "/api/users/me/collections/2147483647/2147483647")) {
            mvc.perform(patch(target).header("Authorization", bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"tradableReplica\":1}")).andExpect(status().isNotFound());
        }
        assertCounts(owner.id(), 5, 0);
    }

    @Test
    void activeReservationsFormTheLowerBoundAndCanStillSettle() throws Exception {
        update(owner, 5).andExpect(status().isOk());
        int negotiation = reserve(2);
        update(owner, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TRADABLE_COPIES_RESERVED"));
        assertCounts(owner.id(), 5, 5);
        update(owner, 2).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT quantity FROM trade_card_reservations WHERE negotiation_id = :id")
                .param("id", negotiation).query(Integer.class).single()).isEqualTo(2);
        mvc.perform(post("/api/negotiations/" + negotiation + "/acceptances").header("Authorization", bearer(other))
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedOfferVersion\":\"1\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.announcement.status").value("COMPLETED"));
        assertCounts(owner.id(), 3, 0);
        assertCounts(other.id(), 2, 0);
    }

    @Test
    void lowerBoundIncludesAllLiveTradesForTheVariant() throws Exception {
        update(owner, 5).andExpect(status().isOk());
        reserve(2); reserve(2);
        update(owner, 3).andExpect(status().isConflict());
        update(owner, 4).andExpect(status().isOk());
        assertCounts(owner.id(), 5, 4);
    }

    @Test
    void expiredReservationsDoNotPreventSettingZero() throws Exception {
        update(owner, 5).andExpect(status().isOk());
        int negotiation = reserve(2);
        jdbc.sql("UPDATE original_announces SET expires_at = now() - interval '1 minute' WHERE id = (SELECT announce_id FROM current_negotiations WHERE id = :id)")
                .param("id", negotiation).update();
        jdbc.sql("UPDATE trade_card_reservations SET expires_at = now() - interval '1 minute' WHERE negotiation_id = :id")
                .param("id", negotiation).update();
        update(owner, 0).andExpect(status().isOk());
        assertCounts(owner.id(), 5, 0);
    }

    @Test
    void inconsistentReservationStorageFailsClosed() throws Exception {
        update(owner, 5).andExpect(status().isOk());
        int negotiation = reserve(2);
        jdbc.sql("UPDATE trade_card_reservations SET quantity = 1 WHERE negotiation_id = :id").param("id", negotiation).update();
        update(owner, 0).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("RESERVATION_STATE_INVALID"));
        assertCounts(owner.id(), 5, 5);
    }

    @Test
    void concurrentOwnerLockReturns503WithoutPartialChanges() throws Exception {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement("SELECT id FROM users WHERE id = ? FOR UPDATE")) {
                statement.setInt(1, owner.id());
                statement.executeQuery().close();
            }
            update(owner, 3).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("TEMPORARILY_UNAVAILABLE"));
            assertCounts(owner.id(), 5, 0);
            connection.rollback();
        }
        update(owner, 3).andExpect(status().isOk());
    }

    @Test
    void accountDeletedAfterAuthenticationCannotBeUpdatedByTheService() {
        jdbc.sql("UPDATE users SET is_deleted = true WHERE id = :id").param("id", owner.id()).update();
        assertThatThrownBy(() -> collections.updateTradableReplica(owner.id(), card, art, 1))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .satisfies(failure -> assertThat(((org.springframework.web.server.ResponseStatusException) failure).getStatusCode().value())
                        .isEqualTo(401));
        assertCounts(owner.id(), 5, 0);
    }

    private int reserve(int quantity) {
        var body = json.readTree("""
                {"isPrivate":false,"isNegotiable":true,"recipientId":null,
                 "publisherOffer":{"cards":[{"cardId":%d,"cardArtId":%d,"quantity":%d}],"scaglie":"0"},
                 "responderOffer":{"cards":[],"scaglie":"0"}}
                """.formatted(card, art, quantity));
        int announcement = announcements.create(owner.id(), body).announcement().id();
        return negotiations.start(other.id(), announcement, json.readTree("{\"mode\":\"START\",\"proposal\":null}"))
                .negotiation().id();
    }

    private ResultActions update(Session session, int quantity) throws Exception {
        return mvc.perform(patch(path()).header("Authorization", bearer(session)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tradableReplica\":" + quantity + "}"));
    }

    private String path() { return "/api/users/me/collections/" + card + "/" + art; }
    private String bearer(Session session) { return "Bearer " + session.accessToken(); }

    private Session register() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        var result = mvc.perform(post("/api/auth/signin").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("nickname", "patch-" + suffix,
                        "email", suffix + "@example.test", "password", UUID.randomUUID().toString()))))
                .andExpect(status().isCreated()).andReturn();
        var response = json.readTree(result.getResponse().getContentAsString());
        int userId = response.at("/user/id").asInt();
        ids.add(userId);
        return new Session(userId, response.get("accessToken").asString());
    }

    private void own(int user, int cardId, int artId, int count) {
        jdbc.sql("INSERT INTO collections (id_user, id_card, id_card_art, owned_replica, tradable_replica) VALUES (:user, :card, :art, :count, 0)")
                .param("user", user).param("card", cardId).param("art", artId).param("count", count).update();
    }

    private void assertCounts(int user, int owned, int tradable) {
        assertThat(jdbc.sql("SELECT owned_replica, tradable_replica FROM collections WHERE id_user = :user AND id_card = :card AND id_card_art = :art")
                .param("user", user).param("card", card).param("art", art)
                .query((r, i) -> List.of(r.getInt(1), r.getInt(2))).single()).containsExactly(owned, tradable);
    }

    private record Session(int id, String accessToken) {
        @Override public String toString() { return "Session[userId=" + id + "]"; }
    }
}
