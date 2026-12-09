package webapp.auth;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import webapp.locking.LockUnavailable;
import webapp.trade.AnnouncementService;
import webapp.trade.NegotiationService;
import webapp.trade.TradeViews.TradeActionResult;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real F01/F13/F06 commits and competing transactions; every fixture belongs to dedicated users. */
@SpringBootTest(properties = {"app.security.session-token-cleanup-cron=-", "app.security.password-reset-token-cleanup-cron=-"})
class TradeAccountDeletionDatabaseTests {
    @Autowired AuthenticationService authentication;
    @Autowired AnnouncementService announcements;
    @Autowired NegotiationService negotiations;
    @Autowired JdbcClient jdbc;
    @Autowired JsonMapper json;
    @Autowired PlatformTransactionManager transactions;
    @Autowired WebApplicationContext context;
    @MockitoSpyBean AccountRepository accounts;
    AuthenticationService.IssuedSession a, b, c;
    MockMvc mvc;
    int card, art;

    @BeforeEach
    void setUp() {
        a = register(); b = register(); c = register();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        var variant = jdbc.sql("SELECT id_card, id_art FROM cards_arts ORDER BY id_card, id_art LIMIT 1")
                .query((r, i) -> new int[]{r.getInt(1), r.getInt(2)}).single();
        card = variant[0]; art = variant[1];
        for (var session : List.of(a, b, c)) {
            int user = session.user().id();
            // This fixture defines its own tradable collection.
            jdbc.sql("DELETE FROM collections WHERE id_user = :id").param("id", user).update();
            jdbc.sql("UPDATE inventory SET cobalt_shards = 1000 WHERE id_user = :id").param("id", user).update();
            jdbc.sql("""
                    INSERT INTO collections (id_user, id_card, id_card_art, owned_replica, tradable_replica)
                    VALUES (:user, :card, :art, 10, 10)
                    """).param("user", user).param("card", card).param("art", art).update();
        }
        friend(a.user(), b.user());
        friend(b.user(), c.user());
        authentication.requestPasswordReset(a.user().email());
        authentication.requestPasswordReset(b.user().email());
    }

    @AfterEach
    void removeFixtures() {
        reset(accounts);
        var ids = java.util.stream.Stream.of(a, b, c).filter(java.util.Objects::nonNull).map(s -> s.user().id()).toList();
        if (ids.isEmpty()) return;
        jdbc.sql("DELETE FROM current_negotiations WHERE publisher_id IN (:ids) OR responder_id IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM original_announces WHERE publisher_id IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM trades_completed WHERE publisher_id IN (:ids) OR responder_id IN (:ids)").param("ids", ids).update();
        jdbc.sql("DELETE FROM friendships WHERE user_a_id IN (:ids) OR user_b_id IN (:ids)").param("ids", ids).update();
        for (String table : List.of("decks", "collections", "refresh_tokens", "password_reset_tokens", "inventory")) {
            jdbc.sql("DELETE FROM " + table + " WHERE id_user IN (:ids)").param("ids", ids).update();
        }
        jdbc.sql("DELETE FROM users WHERE id IN (:ids)").param("ids", ids).update();
    }

    @ParameterizedTest
    @CsvSource({"PUBLISHER,false,false", "PUBLISHER,true,false", "PRIVATE_RECIPIENT,true,false",
            "PUBLIC_RESPONDER,false,false", "PUBLIC_RESPONDER,false,true", "PRIVATE_RECIPIENT,true,true",
            "PUBLISHER,true,true"})
    void removesAllInvolvedOpenTradesAndBothHoldsButPreservesUnrelatedResources(String role, boolean privateTrade,
            boolean expired) throws Exception {
        var trade = pending(a.user(), b.user(), privateTrade);
        reserveResponder(trade);
        if (expired) expire(trade);
        var unrelated = pending(b.user(), c.user(), true);
        int publicOnly = create(a.user(), null, false).announcement().id();
        int target = role.equals("PUBLISHER") ? a.user().id() : b.user().id();
        var session = role.equals("PUBLISHER") ? a : b;
        String resources = economicState();
        String unrelatedBefore = tradeState(unrelated.announcement().id());
        mvc.perform(delete("/api/auth/users/{id}", target).with(csrf()).header("Authorization", "Bearer " + session.accessToken()))
                .andExpect(status().isNoContent());
        assertThat(tradeState(trade.announcement().id())).isEmpty();
        assertThat(economicState()).isEqualTo(resources);
        assertThat(deleted(target)).isTrue();
        assertThat(count("SELECT count(*) FROM friendships WHERE user_a_id = :id OR user_b_id = :id", target)).isZero();
        assertThat(count("SELECT count(*) FROM password_reset_tokens WHERE id_user = :id", target)).isZero();
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE id_user = :id AND revoked_at IS NULL", target)).isZero();
        if (target == a.user().id()) {
            assertThat(tradeState(publicOnly)).isEmpty();
            assertThat(tradeState(unrelated.announcement().id())).isEqualTo(unrelatedBefore);
        } else {
            // b is also publisher in the second trade; a's unclaimed public offer survives.
            assertThat(tradeState(unrelated.announcement().id())).isEmpty();
            assertThat(tradeState(publicOnly)).isNotEmpty();
        }
        assertThat(count("""
                SELECT count(*) FROM current_negotiations WHERE publisher_id = :id OR responder_id = :id
                """, target)).isZero();
        assertThat(count("SELECT count(*) FROM trade_token_reservations WHERE id_user = :id", target)).isZero();
        assertThat(count("SELECT count(*) FROM trade_card_reservations WHERE id_user = :id", target)).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void deletesPublishedAnnouncementsWithoutNegotiationsRegardlessOfTtl(boolean expired) {
        var trade = create(a.user(), null, false);
        if (expired) expire(trade);
        authentication.deleteAccount(a.user(), a.user().id());
        assertThat(tradeState(trade.announcement().id())).isEmpty();
    }

    @Test
    void adminDeletionLocksCallerTargetAndCounterpartsInTheCommonOrder() throws Exception {
        var trade = pending(a.user(), b.user(), false);
        jdbc.sql("UPDATE users SET id_role = (SELECT id FROM roles WHERE code = 'ADMIN') WHERE id = :id")
                .param("id", c.user().id()).update();
        mvc.perform(delete("/api/auth/users/{id}", b.user().id()).with(csrf())
                        .header("Authorization", "Bearer " + c.accessToken()))
                .andExpect(status().isNoContent());
        assertThat(tradeState(trade.announcement().id())).isEmpty();
        assertThat(deleted(b.user().id())).isTrue();
        assertThat(deleted(a.user().id())).isFalse();
        assertThat(deleted(c.user().id())).isFalse();
    }

    @Test
    void completedTransfersHistoryAndTerminalAnnouncementsSurviveRepeatedAdminDeletion() throws Exception {
        var trade = pending(a.user(), b.user(), true);
        var completed = negotiations.accept(b.user().id(), trade.negotiation().id(), version());
        assertThat(completed.trade()).isNotNull();
        assertThat(balance(a.user().id())).isEqualTo(975);
        assertThat(balance(b.user().id())).isEqualTo(1025);
        assertThat(count("SELECT tradable_replica FROM collections WHERE id_user = :id", a.user().id())).isEqualTo(8);
        assertThat(count("SELECT tradable_replica FROM collections WHERE id_user = :id", b.user().id())).isEqualTo(9);
        for (String status : List.of("CANCELLED", "EXPIRED")) {
            int id = create(a.user(), null, false).announcement().id();
            jdbc.sql("UPDATE original_announces SET status = :status WHERE id = :id").param("status", status).param("id", id).update();
        }
        String history = completedState(), resources = economicState(), terminal = announcementsState();
        jdbc.sql("UPDATE users SET id_role = (SELECT id FROM roles WHERE code = 'ADMIN') WHERE id = :id")
                .param("id", c.user().id()).update();
        var caller = new UserProfile(c.user().id(), c.user().nickname(), c.user().email(), "ADMIN", 0, null);
        for (int attempt = 0; attempt < 2; attempt++) {
            authentication.deleteAccount(caller, a.user().id());
            assertThat(completedState()).isEqualTo(history);
            assertThat(economicState()).isEqualTo(resources);
            assertThat(announcementsState()).isEqualTo(terminal);
        }
        mvc.perform(get("/api/trades/" + completed.trade().id()).header("Authorization", "Bearer " + b.accessToken()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.publisherId").value(a.user().id()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"TOKEN_HOLD", "CARD_HOLD", "NEGOTIATION", "ANNOUNCEMENT", "SOFT_DELETE"})
    void injectedFailureRestoresTradesFriendshipsTokensAndAccount(String stage) {
        var trade = pending(a.user(), b.user(), false);
        reserveResponder(trade);
        String before = allState();
        String table = switch (stage) {
            case "TOKEN_HOLD" -> "trade_token_reservations";
            case "CARD_HOLD" -> "trade_card_reservations";
            case "NEGOTIATION" -> "current_negotiations";
            case "ANNOUNCEMENT" -> "original_announces";
            default -> null;
        };
        var tx = new TransactionTemplate(transactions);
        assertThatThrownBy(() -> tx.executeWithoutResult(ignored -> {
            if (table != null) {
                jdbc.sql("""
                        CREATE FUNCTION pg_temp.reject_trade_cleanup() RETURNS trigger LANGUAGE plpgsql AS
                        $$ BEGIN RAISE EXCEPTION 'injected account cleanup failure'; END $$
                        """).update();
                // The DDL and trigger vanish with the failed transaction; other tests never inherit them.
                jdbc.sql("CREATE TRIGGER reject_trade_cleanup BEFORE DELETE ON " + table
                        + " FOR EACH ROW EXECUTE FUNCTION pg_temp.reject_trade_cleanup()").update();
            } else {
                doThrow(new IllegalStateException("injected final failure")).when(accounts).markDeleted(a.user().id());
            }
            authentication.deleteAccount(a.user(), a.user().id());
        })).isInstanceOf(RuntimeException.class);
        assertThat(allState()).isEqualTo(before);
        assertThat(deleted(a.user().id())).isFalse();
    }

    @Test
    void releasesBothKindsOfHoldsBeforeNegotiationsAndAnnouncements() {
        var trade = pending(a.user(), b.user(), true);
        reserveResponder(trade);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            jdbc.sql("""
                    CREATE FUNCTION pg_temp.check_trade_cleanup_order() RETURNS trigger LANGUAGE plpgsql AS $$
                    BEGIN
                        IF TG_TABLE_NAME = 'current_negotiations' THEN
                            IF EXISTS (SELECT 1 FROM trade_token_reservations WHERE negotiation_id = OLD.id)
                                OR EXISTS (SELECT 1 FROM trade_card_reservations WHERE negotiation_id = OLD.id) THEN
                                RAISE EXCEPTION 'holds must be released first';
                            END IF;
                        ELSE
                            IF EXISTS (SELECT 1 FROM current_negotiations WHERE announce_id = OLD.id) THEN
                                RAISE EXCEPTION 'negotiation must be removed first';
                            END IF;
                        END IF;
                        RETURN OLD;
                    END $$
                    """).update();
            for (String table : List.of("current_negotiations", "original_announces")) {
                jdbc.sql("CREATE TRIGGER check_trade_cleanup_order BEFORE DELETE ON " + table
                        + " FOR EACH ROW EXECUTE FUNCTION pg_temp.check_trade_cleanup_order()").update();
            }
            authentication.deleteAccount(a.user(), a.user().id());
            assertThat(tradeState(trade.announcement().id())).isEmpty();
            // Roll back test-only triggers together with this successful deletion.
            status.setRollbackOnly();
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void changedDiscoveryRollsBackWithoutRetryOrExtendingUserLocks(boolean settlement) throws Exception {
        var trade = settlement ? pending(a.user(), b.user(), false) : create(a.user(), null, false);
        String before = economicState();
        AtomicInteger discoveryCalls = new AtomicInteger();
        doAnswer(invocation -> {
            Object discovered = invocation.callRealMethod();
            discoveryCalls.incrementAndGet();
            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                executor.submit(() -> {
                    if (settlement) negotiations.accept(b.user().id(), trade.negotiation().id(), version());
                    else negotiations.start(b.user().id(), trade.announcement().id(), json.readTree("{\"mode\":\"START\",\"proposal\":null}"));
                }).get(10, TimeUnit.SECONDS);
            }
            return discovered;
        }).when(accounts).discoverDeletionParticipants(a.user().id(), a.user().id());
        mvc.perform(delete("/api/auth/users/{id}", a.user().id()).with(csrf()).header("Authorization", "Bearer " + a.accessToken()))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("TEMPORARILY_UNAVAILABLE"));
        assertThat(discoveryCalls).hasValue(1);
        assertThat(deleted(a.user().id())).isFalse();
        assertThat(count("SELECT count(*) FROM refresh_tokens WHERE id_user = :id AND revoked_at IS NULL", a.user().id())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM password_reset_tokens WHERE id_user = :id", a.user().id())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM friendships WHERE user_a_id = :id OR user_b_id = :id", a.user().id())).isEqualTo(1);
        if (settlement) {
            assertThat(completedState()).isNotEmpty();
            assertThat(balance(a.user().id())).isEqualTo(975);
        } else {
            assertThat(economicState()).isEqualTo(before);
            assertThat(count("SELECT count(*) FROM current_negotiations WHERE responder_id = :id", b.user().id())).isEqualTo(1);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void settlementAndDeletionContendWithoutPartialTransfersOrHistory(boolean deletionFirst) throws Exception {
        var trade = pending(a.user(), b.user(), false);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        if (deletionFirst) {
            doAnswer(invocation -> {
                entered.countDown();
                assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
                return invocation.callRealMethod();
            }).when(accounts).markDeleted(a.user().id());
        }
        var tx = new TransactionTemplate(transactions);
        String before = economicState();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> {
                if (deletionFirst) authentication.deleteAccount(a.user(), a.user().id());
                else tx.executeWithoutResult(ignored -> {
                    negotiations.accept(b.user().id(), trade.negotiation().id(), version());
                    entered.countDown();
                    try { assertThat(release.await(10, TimeUnit.SECONDS)).isTrue(); }
                    catch (InterruptedException failure) { throw new RuntimeException(failure); }
                });
            });
            try {
                assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
                if (deletionFirst) {
                    var second = executor.submit(() -> negotiations.accept(b.user().id(), trade.negotiation().id(), version()));
                    assertThatThrownBy(() -> second.get(3, TimeUnit.SECONDS)).hasCauseInstanceOf(LockUnavailable.class);
                } else {
                    mvc.perform(delete("/api/auth/users/{id}", a.user().id()).with(csrf()).header("Authorization", "Bearer " + a.accessToken()))
                            .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("TEMPORARILY_UNAVAILABLE"));
                }
            } finally { release.countDown(); }
            first.get(10, TimeUnit.SECONDS);
        }
        if (deletionFirst) {
            assertThat(tradeState(trade.announcement().id())).isEmpty();
            assertThat(completedState()).isEmpty();
            assertThat(economicState()).isEqualTo(before);
            assertThat(deleted(a.user().id())).isTrue();
        } else {
            String history = completedState(), after = economicState();
            authentication.deleteAccount(a.user(), a.user().id());
            assertThat(completedState()).isEqualTo(history).isNotEmpty();
            assertThat(economicState()).isEqualTo(after);
        }
    }

    @Test
    void busyCounterpartFailsImmediatelyAndPreservesAllCleanupEffects() throws Exception {
        pending(a.user(), b.user(), true);
        String before = allState();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var holder = executor.submit(() -> new TransactionTemplate(transactions).executeWithoutResult(ignored -> {
                jdbc.sql("SELECT id FROM users WHERE id = :id FOR UPDATE").param("id", b.user().id()).query(Integer.class).single();
                entered.countDown();
                try { assertThat(release.await(10, TimeUnit.SECONDS)).isTrue(); }
                catch (InterruptedException failure) { throw new RuntimeException(failure); }
            }));
            try {
                assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
                var deletion = executor.submit(() -> authentication.deleteAccount(a.user(), a.user().id()));
                assertThatThrownBy(() -> deletion.get(3, TimeUnit.SECONDS)).hasCauseInstanceOf(LockUnavailable.class);
            } finally { release.countDown(); }
            holder.get(10, TimeUnit.SECONDS);
        }
        assertThat(allState()).isEqualTo(before);
    }

    private AuthenticationService.IssuedSession register() {
        String name = "td" + UUID.randomUUID().toString().replace("-", "").substring(0, 15);
        return authentication.register(name, name + "@example.invalid", "test password");
    }

    private void friend(UserProfile first, UserProfile second) {
        jdbc.sql("""
                INSERT INTO friendships (user_a_id, user_b_id, requested_by, status, accepted_at)
                VALUES (:a, :b, :a, 'accepted', clock_timestamp())
                """).param("a", Math.min(first.id(), second.id())).param("b", Math.max(first.id(), second.id())).update();
    }

    private TradeActionResult create(UserProfile publisher, UserProfile responder, boolean privateTrade) {
        return announcements.create(publisher.id(), json.readTree("""
                {"isPrivate":%s,"isNegotiable":true,"recipientId":%s,
                 "publisherOffer":{"cards":[{"cardId":%d,"cardArtId":%d,"quantity":2}],"scaglie":"50"},
                 "responderOffer":{"cards":[{"cardId":%d,"cardArtId":%d,"quantity":1}],"scaglie":"25"}}
                """.formatted(privateTrade, privateTrade ? responder.id() : "null", card, art, card, art)));
    }

    private TradeActionResult pending(UserProfile publisher, UserProfile responder, boolean privateTrade) {
        var trade = create(publisher, responder, privateTrade);
        return privateTrade ? trade : negotiations.start(responder.id(), trade.announcement().id(),
                json.readTree("{\"mode\":\"START\",\"proposal\":null}"));
    }

    private tools.jackson.databind.JsonNode version() { return json.readTree("{\"expectedOfferVersion\":\"1\"}"); }

    private void reserveResponder(TradeActionResult trade) {
        // Both accepted sides normally settle immediately. Seed this committed state to prove cleanup
        // releases both sides, including expired residue, without calling settlement or validating offers.
        int id = trade.negotiation().id(), user = trade.negotiation().responderId();
        jdbc.sql("""
                INSERT INTO trade_token_reservations (negotiation_id, id_user, offer_version, token_amount, expires_at)
                SELECT :id, :user, 1, 25, expires_at FROM original_announces WHERE id = :announce
                """).param("id", id).param("user", user).param("announce", trade.announcement().id()).update();
        jdbc.sql("""
                INSERT INTO trade_card_reservations (negotiation_id, id_user, id_card, id_card_art, offer_version, quantity, expires_at)
                SELECT :id, :user, :card, :art, 1, 1, expires_at FROM original_announces WHERE id = :announce
                """).param("id", id).param("user", user).param("card", card).param("art", art)
                .param("announce", trade.announcement().id()).update();
        jdbc.sql("UPDATE current_negotiations SET r_acceptance = true WHERE id = :id").param("id", id).update();
    }

    private void expire(TradeActionResult trade) {
        jdbc.sql("UPDATE original_announces SET expires_at = clock_timestamp() - interval '1 second' WHERE id = :id")
                .param("id", trade.announcement().id()).update();
        if (trade.negotiation() != null) for (String table : List.of("trade_token_reservations", "trade_card_reservations")) {
            jdbc.sql("UPDATE " + table + " SET expires_at = clock_timestamp() - interval '1 second' WHERE negotiation_id = :id")
                    .param("id", trade.negotiation().id()).update();
        }
    }

    private boolean deleted(int user) { return jdbc.sql("SELECT is_deleted FROM users WHERE id = :id").param("id", user).query(Boolean.class).single(); }
    private int balance(int user) { return count("SELECT cobalt_shards FROM inventory WHERE id_user = :id", user); }
    private int count(String sql, int user) { return jdbc.sql(sql).param("id", user).query(Integer.class).single(); }
    private List<Integer> users() { return List.of(a.user().id(), b.user().id(), c.user().id()); }
    private String rows(String table, String predicate) {
        return String.join("\n", jdbc.sql("SELECT to_jsonb(t)::text FROM " + table + " t WHERE " + predicate + " ORDER BY to_jsonb(t)::text")
                .param("ids", users()).query(String.class).list());
    }
    private String completedState() { return rows("trades_completed", "publisher_id IN (:ids) OR responder_id IN (:ids)"); }
    private String economicState() { return rows("inventory", "id_user IN (:ids)") + rows("collections", "id_user IN (:ids)"); }
    private String announcementsState() { return rows("original_announces", "publisher_id IN (:ids)"); }
    private String tradeState(int id) {
        var state = new java.util.ArrayList<String>();
        state.addAll(jdbc.sql("SELECT to_jsonb(a)::text FROM original_announces a WHERE id = :id")
                .param("id", id).query(String.class).list());
        state.addAll(jdbc.sql("SELECT to_jsonb(n)::text FROM current_negotiations n WHERE announce_id = :id")
                .param("id", id).query(String.class).list());
        for (String table : List.of("trade_token_reservations", "trade_card_reservations")) {
            state.addAll(jdbc.sql("SELECT to_jsonb(h)::text FROM " + table
                    + " h JOIN current_negotiations n ON n.id = h.negotiation_id WHERE n.announce_id = :id ORDER BY to_jsonb(h)::text")
                    .param("id", id).query(String.class).list());
        }
        return String.join("\n", state);
    }
    private String allState() {
        String result = economicState() + completedState() + announcementsState();
        for (String table : List.of("trade_token_reservations", "trade_card_reservations", "refresh_tokens", "password_reset_tokens")) {
            result += rows(table, "id_user IN (:ids)");
        }
        return result + rows("current_negotiations", "publisher_id IN (:ids) OR responder_id IN (:ids)")
                + rows("friendships", "user_a_id IN (:ids) OR user_b_id IN (:ids)") + rows("users", "id IN (:ids)");
    }
}
