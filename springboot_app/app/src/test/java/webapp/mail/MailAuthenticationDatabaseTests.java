package webapp.mail;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import webapp.AppApplication;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Real F01 HTTP flows and commits on the dedicated test database, with a controlled in-memory SMTP double. */
@SpringBootTest(classes = AppApplication.class, properties = {
        "app.security.session-token-cleanup-cron=-", "app.security.password-reset-token-cleanup-cron=-",
        "spring.mail.host=smtp.example.invalid", "spring.mail.port=587",
        "spring.mail.username=sender@example.invalid", "spring.mail.password=test-only-password",
        "app.mail.from=sender@example.invalid", "app.mail.password-reset-url=https://example.invalid/reset"})
@Import(MailAuthenticationDatabaseTests.TransportConfiguration.class)
class MailAuthenticationDatabaseTests {
    @Autowired private WebApplicationContext context;
    @Autowired private JdbcClient jdbc;
    @Autowired private PlatformTransactionManager transactions;
    @Autowired private SmtpDouble smtp;
    @Autowired @Qualifier("mailExecutor") private ThreadPoolExecutor executor;
    @MockitoSpyBean private MailDispatcher dispatcher;
    private MockMvc mvc;
    private final List<String> createdEmails = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        smtp.messages.clear();
        smtp.completed.clear();
        smtp.attempts.set(0);
        smtp.gate.set(null);
        smtp.fail = false;
        clearInvocations(dispatcher);
    }

    @AfterEach
    void cleanUp() throws Exception {
        for (int i = 0; i < smtp.attempts.get(); i++) {
            assertThat(smtp.completed.poll(10, TimeUnit.SECONDS)).as("SMTP double finished").isTrue();
        }
        if (!createdEmails.isEmpty()) {
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                for (String table : List.of("password_reset_tokens", "refresh_tokens", "collections", "inventory")) {
                    jdbc.sql("DELETE FROM " + table + " WHERE id_user IN (SELECT id FROM users WHERE email IN (:emails))")
                            .param("emails", createdEmails).update();
                }
                jdbc.sql("DELETE FROM users WHERE email IN (:emails)").param("emails", createdEmails).update();
                jdbc.sql("DELETE FROM roles WHERE code = 'MAIL_TEST_OTHER'").update();
            });
        }
    }

    @Test
    void registrationRecoveryAndResetSendOnlyAfterRealCommitsAndKeepOnlyTokenHash() throws Exception {
        String email = register();
        assertThat(smtp.next().getSubject()).isEqualTo("Benvenuto in Cinder Rift!");
        mvc.perform(post("/api/auth/password-reset-requests").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}")).andExpect(status().isAccepted());
        MimeMessage recovery = smtp.next();
        String plain = ((Multipart) recovery.getContent()).getBodyPart(0).getContent().toString();
        String token = plain.substring(plain.indexOf("#token=") + 7).lines().findFirst().orElseThrow().strip();
        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.US_ASCII)));
        var stored = jdbc.sql("SELECT token_hash, expires_at FROM password_reset_tokens WHERE id_user = (SELECT id FROM users WHERE email = :email)")
                .param("email", email).query((row, number) -> new ResetRow(row.getString("token_hash"),
                        row.getObject("expires_at", OffsetDateTime.class))).single();
        assertThat(stored.hash()).isEqualTo(hash).isNotEqualTo(token);
        assertThat(plain).contains(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss 'UTC'", Locale.ITALIAN)
                .withZone(ZoneOffset.UTC).format(stored.expiry()));
        mvc.perform(post("/api/auth/password-resets").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"newPassword\":\"changed test password\"}"))
                .andExpect(status().isNoContent());
        MimeMessage confirmation = smtp.next();
        assertThat(confirmation.getSubject()).isEqualTo("La tua password di Cinder Rift è stata modificata");
        assertThat(((Multipart) confirmation.getContent()).getBodyPart(0).getContent().toString())
                .contains("Le sessioni precedenti sono state revocate").doesNotContain("changed test password", token);
        assertThat(jdbc.sql("SELECT count(*) FROM refresh_tokens WHERE id_user = (SELECT id FROM users WHERE email = :email) AND revoked_at IS NULL")
                .param("email", email).query(Integer.class).single()).isZero();
        verify(dispatcher, times(1)).welcome(eq(email), anyString());
        verify(dispatcher, times(1)).passwordReset(eq(email), anyString(), eq(token), any());
        verify(dispatcher, times(1)).passwordChanged(eq(email), anyString());
    }

    @Test
    void rollbackDoesNotSubmitWelcomeAndFailedRegistrationDoesNotScheduleAnother() throws Exception {
        long tasks = executor.getTaskCount();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            try {
                register(suffix);
            } catch (Exception exception) {
                throw new AssertionError(exception);
            }
            assertThat(executor.getTaskCount()).isEqualTo(tasks);
            status.setRollbackOnly();
        });
        assertThat(executor.getTaskCount()).isEqualTo(tasks);
        assertThat(jdbc.sql("SELECT count(*) FROM users WHERE email = :email")
                .param("email", suffix + "@example.invalid").query(Integer.class).single()).isZero();
        String email = register(suffix);
        smtp.next();
        clearInvocations(dispatcher);
        mvc.perform(post("/api/auth/signin").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nickname\":\"duplicate-" + suffix + "\",\"email\":\"" + email
                        + "\",\"password\":\"test password\"}")).andExpect(status().isConflict());
        verifyNoInteractions(dispatcher);
    }

    @Test
    void unknownDeletedAndUnsupportedAccountsKeepGenericResponseWithoutDispatch() throws Exception {
        String deleted = register();
        smtp.next();
        String unsupported = register();
        smtp.next();
        jdbc.sql("UPDATE users SET is_deleted = true WHERE email = :email").param("email", deleted).update();
        jdbc.sql("INSERT INTO roles(code) VALUES ('MAIL_TEST_OTHER') ON CONFLICT DO NOTHING").update();
        jdbc.sql("UPDATE users SET id_role = (SELECT id FROM roles WHERE code = 'MAIL_TEST_OTHER') WHERE email = :email")
                .param("email", unsupported).update();
        clearInvocations(dispatcher);
        String response = null;
        for (String email : new String[] {"unknown-" + UUID.randomUUID() + "@example.invalid", deleted, unsupported}) {
            String body = mvc.perform(post("/api/auth/password-reset-requests").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\"}")).andExpect(status().isAccepted())
                    .andReturn().getResponse().getContentAsString();
            if (response == null) { response = body; }
            assertThat(body).isEqualTo(response);
        }
        verifyNoInteractions(dispatcher);
    }

    @Test
    void blockedSmtpDoesNotDelayHttpAndFailureDoesNotRollBackRegistration() throws Exception {
        CountDownLatch gate = new CountDownLatch(1);
        smtp.gate.set(gate);
        smtp.fail = true;
        try (var request = Executors.newSingleThreadExecutor()) {
            try {
                var response = request.submit(() -> { return register(); });
                smtp.next();
                String email = response.get(5, TimeUnit.SECONDS);
                assertThat(jdbc.sql("SELECT count(*) FROM users WHERE email = :email")
                        .param("email", email).query(Integer.class).single()).isEqualTo(1);
            } finally {
                gate.countDown();
            }
        }
    }

    private String register() throws Exception {
        return register(UUID.randomUUID().toString().substring(0, 8));
    }

    private String register(String suffix) throws Exception {
        String email = suffix + "@example.invalid";
        mvc.perform(post("/api/auth/signin").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nickname\":\"Mail-" + suffix + "\",\"email\":\"" + email
                        + "\",\"password\":\"test password\"}")).andExpect(status().isCreated());
        createdEmails.add(email);
        return email;
    }

    private record ResetRow(String hash, OffsetDateTime expiry) {}

    static class SmtpDouble {
        final BlockingQueue<MimeMessage> messages = new LinkedBlockingQueue<>();
        final BlockingQueue<Boolean> completed = new LinkedBlockingQueue<>();
        final java.util.concurrent.atomic.AtomicInteger attempts = new java.util.concurrent.atomic.AtomicInteger();
        final AtomicReference<CountDownLatch> gate = new AtomicReference<>();
        volatile boolean fail;
        final JavaMailSender sender = mock(JavaMailSender.class);

        SmtpDouble() {
            when(sender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
            doAnswer(invocation -> {
                MimeMessage message = invocation.getArgument(0);
                message.saveChanges();
                attempts.incrementAndGet();
                messages.add(message);
                try {
                    CountDownLatch current = gate.get();
                    if (current != null) { assertThat(current.await(10, TimeUnit.SECONDS)).isTrue(); }
                    if (fail) { throw new MailSendException("test-only SMTP failure"); }
                    return null;
                } finally {
                    completed.add(true);
                }
            }).when(sender).send(any(MimeMessage.class));
        }

        MimeMessage next() throws Exception {
            MimeMessage message = messages.poll(10, TimeUnit.SECONDS);
            assertThat(message).as("One asynchronous email").isNotNull();
            return message;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TransportConfiguration {
        @Bean SmtpDouble smtpDouble() { return new SmtpDouble(); }
        @Bean @Primary MailTransport controlledTransport(SmtpDouble smtp) {
            MailTransport transport = mock(MailTransport.class);
            when(transport.sender()).thenReturn(smtp.sender);
            return transport;
        }
    }
}
