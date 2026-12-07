package webapp.mail;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmailSenderServiceTests {
    private static final String TOKEN = "a".repeat(43);
    private final MailTemplateService templates = new MailTemplateService();
    private JavaMailSender smtp;
    private MailTransport transport;
    private EmailSenderService service;
    private final List<MimeMessage> sent = new ArrayList<>();

    @BeforeEach
    void setUp() {
        smtp = mock(JavaMailSender.class);
        transport = mock(MailTransport.class);
        when(transport.sender()).thenReturn(smtp);
        when(smtp.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        doAnswer(invocation -> {
            MimeMessage message = invocation.getArgument(0);
            message.saveChanges();
            sent.add(message);
            return null;
        }).when(smtp).send(any(MimeMessage.class));
        service = new EmailSenderService(new MailSettings(MailTestSettings.environment()), transport, templates);
    }

    @Test
    void allThreeMessagesUseApprovedSubjectsUtf8AndTextHtmlAlternatives() throws Exception {
        service.welcome("player@example.invalid", "Rift & <Player>");
        service.passwordReset("player@example.invalid", "Rift & <Player>", TOKEN,
                Instant.parse("2026-12-06T14:03:02Z"));
        service.passwordChanged("player@example.invalid", "Rift & <Player>");
        assertThat(sent).hasSize(3);
        assertThat(sent.stream().map(message -> {
            try { return message.getSubject(); } catch (Exception exception) { throw new AssertionError(exception); }
        })).containsExactly("Benvenuto in Cinder Rift!", "Reimposta la password di Cinder Rift",
                "La tua password di Cinder Rift è stata modificata");
        for (MimeMessage message : sent) {
            InternetAddress from = (InternetAddress) message.getFrom()[0];
            assertThat(from.getAddress()).isEqualTo("sender@example.invalid");
            assertThat(from.getPersonal()).isEqualTo("Cinder Rift");
            assertThat(message.getAllRecipients()).hasSize(1);
            assertThat(message.isMimeType("multipart/alternative")).isTrue();
            Multipart parts = (Multipart) message.getContent();
            assertThat(parts.getCount()).isEqualTo(2);
            assertThat(parts.getBodyPart(0).getContentType().toLowerCase()).contains("text/plain", "charset=utf-8");
            assertThat(parts.getBodyPart(1).getContentType().toLowerCase()).contains("text/html", "charset=utf-8");
            assertThat(parts.getBodyPart(0).getContent().toString()).contains("Rift & <Player>", "Il team di Cinder Rift");
            assertThat(parts.getBodyPart(1).getContent().toString()).contains("Rift &amp; &lt;Player&gt;")
                    .doesNotContain("<Player>", "th:text", "${");
        }
        Multipart reset = (Multipart) sent.get(1).getContent();
        for (int i = 0; i < 2; i++) {
            assertThat(reset.getBodyPart(i).getContent().toString()).contains(
                    "https://example.invalid/reset#token=" + TOKEN, "06/12/2026 14:03:02 UTC",
                    "utilizzabile una sola volta", "non verrà modificata").doesNotContain("?token=");
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"invalid", "a@example.invalid,b@example.invalid", "Players:player@example.invalid;",
            "a@example.invalid\r\nBcc: b@example.invalid"})
    void invalidRecipientNeverReachesRenderingOrTransport(String recipient) {
        MailTemplateService renderer = mock(MailTemplateService.class);
        var sender = new EmailSenderService(new MailSettings(MailTestSettings.environment()), transport, renderer);
        sender.welcome(recipient, "Player");
        verifyNoInteractions(renderer, transport, smtp);
    }

    @Test
    void renderingFailureNeverReachesSmtp() {
        MailTemplateService renderer = mock(MailTemplateService.class);
        when(renderer.render(any(), any())).thenThrow(new IllegalStateException("test rendering failure"));
        var sender = new EmailSenderService(new MailSettings(MailTestSettings.environment()), transport, renderer);
        assertThatCode(() -> sender.welcome("player@example.invalid", "Player")).doesNotThrowAnyException();
        verifyNoInteractions(transport, smtp);
    }

    @Test
    void smtpFailureIsSwallowedAndNeverRetried() {
        doThrow(new MailSendException("test SMTP failure")).when(smtp).send(any(MimeMessage.class));
        assertThatCode(() -> service.welcome("player@example.invalid", "Player")).doesNotThrowAnyException();
        verify(smtp, times(1)).send(any(MimeMessage.class));
    }

    @Test
    void missingRecoveryUrlLeavesWelcomeAndConfirmationEnabled() {
        var settings = new MailSettings(MailTestSettings.environment().withProperty("app.mail.password-reset-url", ""));
        var sender = new EmailSenderService(settings, transport, templates);
        sender.passwordReset("player@example.invalid", "Player", TOKEN, Instant.now());
        verifyNoInteractions(transport, smtp);
        sender.welcome("player@example.invalid", "Player");
        sender.passwordChanged("player@example.invalid", "Player");
        assertThat(sent).hasSize(2);
    }

    @Test
    void invalidVariablesOrDisabledTransportNeverSend() {
        service.welcome("player@example.invalid", " ");
        service.passwordReset("player@example.invalid", "Player", "bad token", Instant.now());
        service.passwordReset("player@example.invalid", "Player", TOKEN, null);
        verifyNoInteractions(transport, smtp);
        var settings = new MailSettings(MailTestSettings.environment().withProperty("spring.mail.port", "bad"));
        new EmailSenderService(settings, transport, templates).welcome("player@example.invalid", "Player");
        verifyNoInteractions(transport, smtp);
    }

    @Test
    void textAndHtmlResolversEscapeOnlyTheHtmlAndPreserveApprovedContent() {
        for (String template : List.of("conferma-registrazione", "recupero-password", "conferma-cambio-password")) {
            var bodies = templates.render(template, Map.of("nickname", "<script>alert('è')</script> & \"",
                    "passwordResetUrl", "https://example.invalid/reset?lang=it&mode=reset#token=" + TOKEN,
                    "expiresAtText", "06/12/2026 14:03:02 UTC"));
            assertThat(bodies.html()).doesNotContain("<script>").contains("&lt;script&gt;", "max-width:600px");
            assertThat(bodies.text()).contains("<script>alert('è')</script> & \"", "Cinder Rift");
        }
    }
}
