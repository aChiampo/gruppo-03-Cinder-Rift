package webapp.mail;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

/** Performs a single best-effort attempt; callers must dispatch this work after commit. */
@Service
class EmailSenderService {
    private static final DateTimeFormatter EXPIRY = DateTimeFormatter
            .ofPattern("dd/MM/yyyy HH:mm:ss 'UTC'", Locale.ITALIAN).withZone(ZoneOffset.UTC);
    private final MailSettings settings;
    private final MailTransport transport;
    private final MailTemplateService templates;

    EmailSenderService(MailSettings settings, MailTransport transport, MailTemplateService templates) {
        this.settings = settings;
        this.transport = transport;
        this.templates = templates;
    }

    void welcome(String recipient, String nickname) {
        if (validNickname(nickname)) {
            send(recipient, "Benvenuto in Cinder Rift!", "conferma-registrazione", Map.of("nickname", nickname));
        }
    }

    void passwordReset(String recipient, String nickname, String token, Instant expiresAt) {
        if (!validNickname(nickname) || token == null || !token.matches("[A-Za-z0-9_-]{43}")
                || expiresAt == null || settings.passwordResetUrl.isEmpty()) {
            return;
        }
        send(recipient, "Reimposta la password di Cinder Rift", "recupero-password", Map.of(
                "nickname", nickname,
                "passwordResetUrl", settings.passwordResetUrl.orElseThrow() + "#token=" + token,
                "expiresAtText", EXPIRY.format(expiresAt)));
    }

    void passwordChanged(String recipient, String nickname) {
        if (validNickname(nickname)) {
            send(recipient, "La tua password di Cinder Rift è stata modificata", "conferma-cambio-password",
                    Map.of("nickname", nickname));
        }
    }

    private void send(String recipient, String subject, String template, Map<String, Object> variables) {
        try {
            if (settings.transport.isEmpty() || !MailSettings.validAddress(recipient)
                    || subject == null || subject.isBlank() || subject.contains("\r") || subject.contains("\n")
                    || template == null || template.isBlank()) {
                return;
            }
            var bodies = templates.render(template, variables);
            var sender = transport.sender();
            if (sender == null) {
                return;
            }
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setValidateAddresses(true);
            helper.setFrom(settings.transport.orElseThrow().from, "Cinder Rift");
            helper.setTo(recipient);
            helper.setSubject(subject);
            // Build alternatives at the root; the helper's two-body overload requires an extra multipart wrapper.
            MimeBodyPart text = new MimeBodyPart();
            text.setText(bodies.text(), StandardCharsets.UTF_8.name());
            MimeBodyPart html = new MimeBodyPart();
            html.setText(bodies.html(), StandardCharsets.UTF_8.name(), "html");
            MimeMultipart alternatives = new MimeMultipart("alternative");
            alternatives.addBodyPart(text);
            alternatives.addBodyPart(html);
            message.setContent(alternatives);
            sender.send(message);
        } catch (Exception exception) {
            // No retries or diagnostic payloads: mail failure must never affect committed F01 work.
        }
    }

    private static boolean validNickname(String nickname) {
        return nickname != null && !nickname.isBlank();
    }
}
