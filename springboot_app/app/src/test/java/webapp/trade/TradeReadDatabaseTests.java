package webapp.trade;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import webapp.auth.UserProfile;
import webapp.economy.ReservationValidationService;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real migrated PostgreSQL fixtures, real Bearer sessions and rollback after each case; no trade seeds. */
@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-", "app.security.password-reset-token-cleanup-cron=-"})
@Transactional
class TradeReadDatabaseTests {
    @Autowired WebApplicationContext context;
    @Autowired JdbcClient jdbc;
    @Autowired JsonMapper json;
    @Autowired org.springframework.security.oauth2.jwt.JwtDecoder decoder;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder encoder;
    @MockitoSpyBean ReservationValidationService validation;
    MockMvc mvc;
    Session a, b, admin;
    int card, art;
    OffsetDateTime now;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        a = register(); b = register(); admin = register();
        // Trade fixtures define ownership explicitly, independently of registration grants.
        jdbc.sql("DELETE FROM collections WHERE id_user IN (:ids)")
                .param("ids", java.util.List.of(a.id, b.id, admin.id)).update();
        jdbc.sql("UPDATE users SET id_role = (SELECT id FROM roles WHERE code = 'ADMIN') WHERE id = :id").param("id", admin.id).update();
        var variant = jdbc.sql("SELECT id_card, id_art FROM cards_arts ORDER BY id_card, id_art LIMIT 1").query((r, i) -> new int[]{r.getInt(1), r.getInt(2)}).single();
        card = variant[0]; art = variant[1];
        now = jdbc.sql("SELECT clock_timestamp()").query(OffsetDateTime.class).single();
        jdbc.sql("UPDATE inventory SET cobalt_shards = 1000 WHERE id_user IN (:ids)").param("ids", java.util.List.of(a.id, b.id, admin.id)).update();
    }

    @AfterEach
    void cleanCommittedFixtures() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) return;
        var ids = java.util.stream.Stream.of(a, b, admin).filter(java.util.Objects::nonNull).map(Session::id).toList();
        if (ids.isEmpty()) return;
        jdbc.sql("DELETE FROM current_negotiations WHERE publisher_id IN (:ids) OR responder_id IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM original_announces WHERE publisher_id IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM trades_completed WHERE publisher_id IN (:ids) OR responder_id IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM decks WHERE id_user IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM collections WHERE id_user IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM refresh_tokens WHERE id_user IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM inventory WHERE id_user IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", ids).update();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void cardValidationCountAndPageShareReadOnlySnapshotDuringConcurrentCollectionChange() throws Exception {
        own(a, 4, 3);
        ReservationValidationService target = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(validation);
        doAnswer(invocation -> {
            var result = invocation.callRealMethod();
            assertThat(jdbc.sql("SHOW transaction_isolation").query(String.class).single()).isEqualTo("repeatable read");
            assertThat(jdbc.sql("SHOW transaction_read_only").query(String.class).single()).isEqualTo("on");
            try (var executor = java.util.concurrent.Executors.newSingleThreadExecutor()) {
                executor.submit(() -> jdbc.sql("UPDATE collections SET owned_replica = 1, tradable_replica = 1 WHERE id_user = :user")
                        .param("user", a.id).update()).get(5, java.util.concurrent.TimeUnit.SECONDS);
            }
            return result;
        }).when(target).validate(eq(a.id), any(OffsetDateTime.class));
        read(a, cards(a)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(3)).andExpect(jsonPath("$.items[0].ownedReplica").value(4));
        reset(target);
        read(a, cards(a)).andExpect(jsonPath("$.items[0].availableQuantity").value(1));
    }

    @Test
    void publicVisibilityAndCanonicalAnnouncementShape() throws Exception {
        int id = announcement(a, "PUBLISHED", false, now.plusDays(1));
        jdbc.sql("UPDATE original_announces SET original_p_cards_offer = CAST(:cards AS jsonb), original_r_token_offer = 2147483647 WHERE id = :id")
                .param("cards", offer(2)).param("id", id).update();
        for (Session caller : new Session[]{a, b, admin}) {
            read(caller, "/api/announcements/" + id).andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.publisherId").value(a.id))
                    .andExpect(jsonPath("$.originalPublisherOffer.cards[0].quantity").value(2))
                    .andExpect(jsonPath("$.originalResponderOffer.scaglie").value("2147483647"))
                    .andExpect(jsonPath("$.negotiationId").value(nullValue()))
                    .andExpect(jsonPath("$.expiresAt", endsWith("Z"))).andExpect(jsonPath("$.*", hasSize(10)));
        }
    }

    @Test
    void pendingPublicAndPrivateResourcesAreParticipantOnlyEvenForAdmin() throws Exception {
        for (boolean privateTrade : new boolean[]{false, true}) {
            int id = announcement(a, "PENDING", privateTrade, now.plusDays(1));
            int negotiation = negotiation(id, a, b);
            for (Session caller : new Session[]{a, b}) {
                read(caller, "/api/announcements/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.negotiationId").value(negotiation));
                read(caller, "/api/negotiations/" + negotiation).andExpect(status().isOk())
                        .andExpect(jsonPath("$.announcementId").value(id)).andExpect(jsonPath("$.offerVersion").value("1"));
            }
            problem(read(admin, "/api/announcements/" + id), 404, "ANNOUNCEMENT_NOT_FOUND");
            problem(read(admin, "/api/negotiations/" + negotiation), 404, "NEGOTIATION_NOT_FOUND");
            read(admin, "/api/negotiations?scope=mine").andExpect(jsonPath("$.totalElements").value(0));
            read(b, "/api/announcements?scope=mine").andExpect(jsonPath("$.totalElements").value(0));
        }
    }

    @Test
    void expirationIsProjectedWithoutMutatingRowsAndTerminalStatesStayTerminal() throws Exception {
        int published = announcement(a, "PUBLISHED", false, now.minusSeconds(1));
        int pending = announcement(a, "PENDING", true, now.minusSeconds(1));
        int negotiation = negotiation(pending, a, b);
        for (int id : new int[]{published, pending}) {
            read(a, "/api/announcements/" + id).andExpect(jsonPath("$.status").value("EXPIRED"));
            problem(read(b, "/api/announcements/" + id), 404, "ANNOUNCEMENT_NOT_FOUND");
        }
        read(b, "/api/negotiations/" + negotiation).andExpect(status().isOk()).andExpect(jsonPath("$.announcementStatus").value("EXPIRED"));
        read(a, "/api/negotiations?scope=mine").andExpect(jsonPath("$.totalElements").value(0));
        read(a, "/api/announcements?scope=marketplace&publisherId=" + a.id).andExpect(jsonPath("$.totalElements").value(0));
        read(a, "/api/announcements?scope=mine&status=EXPIRED").andExpect(jsonPath("$.totalElements").value(2));
        read(a, "/api/announcements?scope=mine&status=PUBLISHED").andExpect(jsonPath("$.totalElements").value(0));
        assertThat(jdbc.sql("SELECT status FROM original_announces WHERE id = :id").param("id", pending).query(String.class).single()).isEqualTo("PENDING");
        for (String state : new String[]{"CANCELLED", "COMPLETED", "EXPIRED"}) {
            int terminal = announcement(a, state, false, now.minusDays(1));
            read(a, "/api/announcements/" + terminal).andExpect(jsonPath("$.status").value(state));
            problem(read(b, "/api/announcements/" + terminal), 404, "ANNOUNCEMENT_NOT_FOUND");
        }
    }

    @Test
    void announcementFiltersCombineOnOriginalOffersWithStablePaging() throws Exception {
        int first = announcement(a, "PUBLISHED", false, now.plusDays(1));
        int second = announcement(a, "PUBLISHED", false, now.plusDays(1));
        announcement(a, "PENDING", false, now.plusDays(1));
        jdbc.sql("UPDATE original_announces SET original_p_cards_offer = CAST(:cards AS jsonb), original_r_cards_offer = CAST(:cards AS jsonb), original_p_token_offer = 10, original_r_token_offer = 20 WHERE id IN (:ids)")
                .param("cards", offer(1)).param("ids", java.util.List.of(first, second)).update();
        String filters = "&publisherId=" + a.id + "&isNegotiable=true&offeredCardId=" + card + "&offeredCardArtId=" + art
                + "&requestedCardId=" + card + "&requestedCardArtId=" + art + "&offeredScaglieMin=10&offeredScaglieMax=10&requestedScaglieMin=20&requestedScaglieMax=20";
        for (String sort : new String[]{"createdAt", "expiresAt"}) {
            for (String direction : new String[]{"asc", "desc"}) {
                String path = "/api/announcements?scope=marketplace" + filters + "&sort=" + sort + "&direction=" + direction + "&size=1";
                read(b, path).andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.items[0].id").value(first));
                read(b, path + "&page=1").andExpect(jsonPath("$.items[0].id").value(second));
                read(b, path + "&page=2147483647").andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(0))).andExpect(jsonPath("$.totalElements").value(2));
            }
        }
        read(a, "/api/announcements?scope=mine&isPrivate=false&status=PUBLISHED&offeredScaglieMin=11").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void negotiationsFilterRoleCounterpartyAcceptanceAndOrder() throws Exception {
        int firstAnnouncement = announcement(a, "PENDING", true, now.plusDays(1));
        int first = negotiation(firstAnnouncement, a, b);
        int second = negotiation(announcement(b, "PENDING", false, now.plusDays(1)), b, a);
        jdbc.sql("UPDATE current_negotiations SET p_acceptance = true, offer_version = 9223372036854775807 WHERE id = :id").param("id", first).update();
        String base = "/api/negotiations?scope=mine";
        read(a, base).andExpect(jsonPath("$.items[*].id", contains(first, second)));
        read(a, base + "&role=publisher&counterpartyId=" + b.id + "&isPrivate=true&awaitingMyAcceptance=false")
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.items[0].offerVersion").value("9223372036854775807"));
        read(b, base + "&role=responder&awaitingMyAcceptance=true").andExpect(jsonPath("$.items[0].id").value(first));
        read(a, base + "&sort=announcementId&direction=desc&size=1").andExpect(jsonPath("$.items[0].id").value(second));
        read(a, base + "&counterpartyId=" + admin.id).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void historyIsParticipantOnlyAndSurvivesAnnouncementRemovalAndCounterpartySoftDelete() throws Exception {
        int first = trade(a, b, true);
        int second = trade(a, b, true);
        trade(b, admin, false);
        jdbc.sql("UPDATE users SET is_deleted = true WHERE id = :id").param("id", b.id).update();
        read(a, "/api/trades/" + first).andExpect(status().isOk()).andExpect(jsonPath("$.responderId").value(b.id))
                .andExpect(jsonPath("$.publisherOffer.scaglie").value("2147483647")).andExpect(jsonPath("$.*", hasSize(8)));
        problem(read(admin, "/api/trades/" + first), 404, "TRADE_NOT_FOUND");
        String dates = "&completedFrom=" + now.toInstant() + "&completedTo=" + now.toInstant();
        read(a, "/api/trades?scope=mine&counterpartyId=" + b.id + "&isPrivate=true" + dates + "&direction=desc")
                .andExpect(jsonPath("$.items[*].id", contains(first, second)));
        read(a, "/api/trades?scope=mine&completedFrom=" + now.plusSeconds(1).toInstant()).andExpect(jsonPath("$.totalElements").value(0));
        problem(read(b, "/api/trades/" + first), 401, "UNAUTHORIZED");
    }

    @Test
    void availabilityCountsBothSidesAndMultipleLiveHoldsIgnoresExpiredOnes() throws Exception {
        own(a, 10, 8);
        int first = negotiation(announcement(a, "PENDING", false, now.plusDays(1)), a, b);
        hold(first, a, true, 200, 2);
        int second = negotiation(announcement(b, "PENDING", true, now.plusDays(1)), b, a);
        hold(second, a, false, 150, 1);
        int expired = negotiation(announcement(a, "PENDING", true, now.minusSeconds(1)), a, b);
        hold(expired, a, true, 900, 7);
        read(a, "/api/users/me/trade-availability").andExpect(status().isOk()).andExpect(jsonPath("$.cobaltShards").value("1000"))
                .andExpect(jsonPath("$.reservedCobaltShards").value("350")).andExpect(jsonPath("$.availableCobaltShards").value("650"))
                .andExpect(jsonPath("$.asOf", endsWith("Z"))).andExpect(jsonPath("$.*", hasSize(4)));
        read(a, cards(a)).andExpect(jsonPath("$.items[0].availableQuantity").value(5))
                .andExpect(jsonPath("$.items[0].ownedReplica").value(10)).andExpect(jsonPath("$.items[0].tradableReplica").value(8))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(3));
        for (Session caller : new Session[]{b, admin}) {
            read(caller, cards(a)).andExpect(jsonPath("$.items[0].availableQuantity").value(5))
                    .andExpect(jsonPath("$.items[0].ownedReplica").doesNotExist()).andExpect(jsonPath("$.items[0].tradableReplica").doesNotExist())
                    .andExpect(jsonPath("$.items[0].reservedQuantity").doesNotExist());
        }
        assertThat(jdbc.sql("SELECT count(*) FROM trade_card_reservations WHERE negotiation_id = :id").param("id", expired).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void cardsFilterCatalogVariantsAndExcludeZeroAvailabilityAndDeletedCards() throws Exception {
        own(a, 4, 3);
        var refs = jdbc.sql("SELECT c.name, f.code AS faction, r.code AS rarity, t.code AS type, e.code AS expansion FROM cards c "
                + webapp.card.CardSearchSql.REFERENCE_JOINS + " WHERE c.id = :id").param("id", card).query((r, i) ->
                        java.util.Map.of("name", r.getString("name"), "faction", r.getString("faction"), "rarity", r.getString("rarity"), "type", r.getString("type"), "expansion", r.getString("expansion"))).single();
        var request = get(cards(a)).header("Authorization", a.bearer()).param("cardId", "" + card).param("cardArtId", "" + art).param("artCode", "STANDARD");
        refs.forEach((key, value) -> request.param(key, value.toLowerCase()));
        mvc.perform(request).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        read(a, cards(a) + "?name=%25").andExpect(jsonPath("$.totalElements").value(0));
        int n = negotiation(announcement(a, "PENDING", false, now.plusDays(1)), a, b);
        hold(n, a, true, 0, 3);
        read(a, cards(a)).andExpect(jsonPath("$.totalElements").value(0));
        jdbc.sql("DELETE FROM current_negotiations WHERE id = :id").param("id", n).update();
        jdbc.sql("UPDATE cards SET is_deleted = true WHERE id = :id").param("id", card).update();
        read(a, cards(a)).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void cardOrderingUsesAscendingVariantIdsForTiesAndPagesKeepRealTotals() throws Exception {
        own(a, 4, 3);
        int alternate = jdbc.sql("INSERT INTO cards_arts (id_card, art_code) VALUES (:card, 'ALTERNATE_ART') RETURNING id_art").param("card", card).query(Integer.class).single();
        jdbc.sql("INSERT INTO collections VALUES (:user, :card, :art, 4, 3)").param("user", a.id).param("card", card).param("art", alternate).update();
        for (String sort : new String[]{"name", "cardId", "availableQuantity"}) {
            for (String direction : new String[]{"asc", "desc"}) {
                String path = cards(a) + "?sort=" + sort + "&direction=" + direction + "&size=1";
                read(a, path).andExpect(jsonPath("$.items[0].cardArtId").value(art)).andExpect(jsonPath("$.totalElements").value(2));
                read(a, path + "&page=1").andExpect(jsonPath("$.items[0].cardArtId").value(alternate));
            }
        }
        read(a, cards(a) + "?artCode=ALTERNATE_ART").andExpect(jsonPath("$.totalElements").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"missingToken", "wrongVersion", "wrongExpiry", "extraUnaccepted", "missingCard", "overdrawnTokens", "overdrawnCards", "missingOwnership"})
    void corruptReservationsFailClosedForBothAvailabilityAndCards(String corruption) throws Exception {
        own(a, 5, 3);
        int n = negotiation(announcement(a, "PENDING", false, now.plusDays(1)), a, b);
        hold(n, a, true, 200, 2);
        String sql = switch (corruption) {
            case "missingToken" -> "DELETE FROM trade_token_reservations";
            case "wrongVersion" -> "UPDATE trade_token_reservations SET offer_version = 2";
            case "wrongExpiry" -> "UPDATE trade_card_reservations SET expires_at = expires_at - interval '1 second'";
            case "extraUnaccepted" -> "UPDATE current_negotiations SET p_acceptance = false";
            case "missingCard" -> "DELETE FROM trade_card_reservations";
            case "overdrawnTokens" -> "UPDATE inventory SET cobalt_shards = 1 WHERE id_user = " + a.id;
            case "overdrawnCards" -> "UPDATE collections SET tradable_replica = 1 WHERE id_user = " + a.id;
            default -> "DELETE FROM collections WHERE id_user = " + a.id;
        };
        jdbc.sql(sql).update();
        problem(read(a, "/api/users/me/trade-availability"), 500, "RESERVATION_STATE_INVALID");
        problem(read(admin, cards(a)), 500, "RESERVATION_STATE_INVALID");
    }

    @Test
    void missingInventoryIsAnInternalErrorRatherThanFreeAvailability() throws Exception {
        jdbc.sql("DELETE FROM inventory WHERE id_user = :id").param("id", a.id).update();
        problem(read(a, "/api/users/me/trade-availability"), 500, "INTERNAL_ERROR");
    }

    @Test
    void emptyListsAndMissingOrDeletedUsers() throws Exception {
        for (String path : new String[]{"/api/announcements?scope=mine", "/api/negotiations?scope=mine", "/api/trades?scope=mine", cards(a)}) {
            read(a, path).andExpect(status().isOk()).andExpect(content().json("{\"items\":[],\"page\":0,\"size\":20,\"totalElements\":0,\"totalPages\":0}"));
        }
        read(admin, "/api/users/me/trade-availability").andExpect(status().isOk()).andExpect(jsonPath("$.reservedCobaltShards").value("0"));
        problem(read(a, "/api/users/2147483647/tradable-cards"), 404, "USER_NOT_FOUND");
        jdbc.sql("UPDATE users SET is_deleted = true WHERE id = :id").param("id", b.id).update();
        problem(read(a, cards(b)), 404, "USER_NOT_FOUND");
        problem(read(a, "/api/announcements/2147483647"), 404, "ANNOUNCEMENT_NOT_FOUND");
        problem(read(a, "/api/negotiations/2147483647"), 404, "NEGOTIATION_NOT_FOUND");
        problem(read(a, "/api/trades/2147483647"), 404, "TRADE_NOT_FOUND");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/announcements", "/api/negotiations", "/api/trades", "/api/announcements/1", "/api/negotiations/1", "/api/trades/1", "/api/users/1/tradable-cards", "/api/users/me/trade-availability"})
    void securityErrorsUseProblemDetailsAndRolesDoNotImplyOwnership(String path) throws Exception {
        problem(mvc.perform(get(path)), 401, "UNAUTHORIZED").andExpect(header().string("WWW-Authenticate", "Bearer"));
        problem(mvc.perform(get(path).header("Authorization", "Bearer invalid")), 401, "UNAUTHORIZED");
        var principal = new UserProfile(a.id, "Test", "test@example.invalid", "OTHER", 0, null);
        problem(mvc.perform(get(path).with(authentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(
                principal, null, java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_OTHER")))))), 403, "FORBIDDEN");
    }

    @Test
    void expiredAndRevokedBearerSessionsReceiveTheF06Envelope() throws Exception {
        var original = decoder.decode(a.token);
        var claims = org.springframework.security.oauth2.jwt.JwtClaimsSet.builder()
                .claims(values -> values.putAll(original.getClaims()))
                .issuedAt(now.minusHours(1).toInstant()).expiresAt(now.minusSeconds(1).toInstant()).build();
        var header = org.springframework.security.oauth2.jwt.JwsHeader.with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build();
        String token = encoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(header, claims)).getTokenValue();
        problem(read(new Session(a.id, token), "/api/users/me/trade-availability"), 401, "UNAUTHORIZED")
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        jdbc.sql("UPDATE refresh_tokens SET revoked_at = now() WHERE id_user = :user").param("user", a.id).update();
        problem(read(a, "/api/announcements?scope=mine"), 401, "UNAUTHORIZED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/announcements", "/api/announcements?scope=all", "/api/announcements?scope=mine&publisherId=1",
            "/api/announcements?scope=marketplace&status=PENDING", "/api/announcements?scope=mine&size=0", "/api/announcements?scope=mine&size=101",
            "/api/announcements?scope=mine&page=-1", "/api/announcements?scope=mine&page=2147483648", "/api/announcements?scope=mine&page=1.0",
            "/api/announcements?scope=mine&page=0&page=1", "/api/announcements?scope=mine&scope=mine", "/api/announcements?scope=mine&direction=DESC",
            "/api/announcements?scope=mine&sort=id", "/api/announcements?scope=mine&isPrivate=1", "/api/announcements?scope=mine&status=expired",
            "/api/announcements?scope=mine&offeredCardArtId=1", "/api/announcements?scope=mine&requestedCardArtId=1",
            "/api/announcements?scope=mine&offeredScaglieMin=01", "/api/announcements?scope=mine&offeredScaglieMax=2147483648",
            "/api/announcements?scope=mine&requestedScaglieMin=2&requestedScaglieMax=1", "/api/announcements?scope=marketplace&publisherId=0",
            "/api/negotiations?scope=mine&role=other", "/api/negotiations?scope=marketplace", "/api/negotiations?scope=mine&awaitingMyAcceptance=yes",
            "/api/negotiations?scope=mine&counterpartyId=0", "/api/trades?scope=mine&sort=createdAt", "/api/trades?scope=mine&completedFrom=2026-11-30",
            "/api/trades?scope=mine&completedFrom=2026-12-01T00:00:00Z&completedTo=2026-11-01T00:00:00Z",
            "/api/users/1/tradable-cards?cardArtId=1", "/api/users/1/tradable-cards?name=", "/api/users/1/tradable-cards?faction=",
            "/api/users/1/tradable-cards?artCode=FULL", "/api/users/1/tradable-cards?sort=ownedReplica", "/api/users/me/trade-availability?userId=1",
            "/api/announcements/1?unknown=1", "/api/negotiations/1?page=0", "/api/trades/1?scope=mine"})
    void invalidQueriesAreRejected(String path) throws Exception { problem(read(a, path), 400, "INVALID_QUERY"); }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc", "2147483648", "1.0"})
    void invalidPathIdentifiersAreRejected(String id) throws Exception {
        for (String resource : new String[]{"announcements/", "negotiations/", "trades/", "users/"}) {
            problem(read(a, "/api/" + resource + id + (resource.equals("users/") ? "/tradable-cards" : "")), 400, "INVALID_PATH");
        }
    }

    @Test
    void writesRequireJsonAndPrivateAvailabilityRouteStaysAbsent() throws Exception {
        problem(mvc.perform(post("/api/announcements").header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{")), 400, "INVALID_REQUEST");
        problem(mvc.perform(put("/api/negotiations/1/offers/current").header("Authorization", a.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{")), 400, "INVALID_REQUEST");
        mvc.perform(get("/api/users/" + b.id + "/trade-availability").header("Authorization", a.bearer())).andExpect(status().isNotFound());
    }

    private int announcement(Session publisher, String state, boolean privateTrade, OffsetDateTime expires) {
        return jdbc.sql("INSERT INTO original_announces (publisher_id, created_at, expires_at, status, is_private, is_negotiable) VALUES (:user, :created, :expires, :status, :private, true) RETURNING id")
                .param("user", publisher.id).param("created", now.minusDays(1)).param("expires", expires).param("status", state).param("private", privateTrade).query(Integer.class).single();
    }
    private int negotiation(int announcement, Session publisher, Session responder) {
        return jdbc.sql("INSERT INTO current_negotiations (announce_id, publisher_id, responder_id, is_private, is_negotiable) SELECT id, :publisher, :responder, is_private, is_negotiable FROM original_announces WHERE id = :id RETURNING id")
                .param("id", announcement).param("publisher", publisher.id).param("responder", responder.id).query(Integer.class).single();
    }
    private int trade(Session publisher, Session responder, boolean privateTrade) {
        int id = announcement(publisher, "COMPLETED", privateTrade, now.plusDays(1));
        int trade = jdbc.sql("INSERT INTO trades_completed (announce_id, publisher_id, responder_id, is_private, completed_at, final_p_token_offer) VALUES (:id, :p, :r, :private, :at, 2147483647) RETURNING id")
                .param("id", id).param("p", publisher.id).param("r", responder.id).param("private", privateTrade).param("at", now).query(Integer.class).single();
        jdbc.sql("DELETE FROM original_announces WHERE id = :id").param("id", id).update();
        return trade;
    }
    private void own(Session user, int owned, int tradable) {
        jdbc.sql("INSERT INTO collections (id_user, id_card, id_card_art, owned_replica, tradable_replica) VALUES (:user, :card, :art, :owned, :tradable)")
                .param("user", user.id).param("card", card).param("art", art).param("owned", owned).param("tradable", tradable).update();
    }
    private void hold(int negotiation, Session user, boolean publisher, int money, int quantity) {
        String side = publisher ? "p" : "r";
        jdbc.sql("UPDATE current_negotiations SET " + side + "_acceptance = true, current_" + side + "_token_offer = :money, current_" + side + "_cards_offer = CAST(:cards AS jsonb) WHERE id = :id")
                .param("id", negotiation).param("money", money).param("cards", quantity == 0 ? "[]" : offer(quantity)).update();
        if (money > 0) jdbc.sql("INSERT INTO trade_token_reservations (negotiation_id, id_user, offer_version, token_amount, expires_at) SELECT :id, :user, 1, :amount, a.expires_at FROM original_announces a JOIN current_negotiations n ON a.id = n.announce_id WHERE n.id = :id")
                .param("id", negotiation).param("user", user.id).param("amount", money).update();
        if (quantity > 0) jdbc.sql("INSERT INTO trade_card_reservations (negotiation_id, id_user, id_card, id_card_art, offer_version, quantity, expires_at) SELECT :id, :user, :card, :art, 1, :quantity, a.expires_at FROM original_announces a JOIN current_negotiations n ON a.id = n.announce_id WHERE n.id = :id")
                .param("id", negotiation).param("user", user.id).param("card", card).param("art", art).param("quantity", quantity).update();
    }
    private String offer(int quantity) { return "[{\"cardId\":" + card + ",\"cardArtId\":" + art + ",\"quantity\":" + quantity + "}]"; }
    private String cards(Session user) { return "/api/users/" + user.id + "/tradable-cards"; }
    private ResultActions read(Session user, String path) throws Exception { return mvc.perform(get(path).header("Authorization", user.bearer())); }
    private ResultActions problem(ResultActions result, int code, String error) throws Exception {
        return result.andExpect(status().is(code)).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(error)).andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").isString()).andExpect(jsonPath("$.status").value(code))
                .andExpect(jsonPath("$.detail").isString()).andExpect(jsonPath("$.instance").isString());
    }
    private Session register() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        JsonNode value = json.readTree(mvc.perform(post("/api/auth/signin").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nickname\":\"Trade-" + suffix + "\",\"email\":\"" + suffix + "@example.invalid\",\"password\":\"Test password 1\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        return new Session(value.path("user").path("id").asInt(), value.path("accessToken").asText());
    }
    private record Session(int id, String token) { String bearer() { return "Bearer " + token; } }
}
