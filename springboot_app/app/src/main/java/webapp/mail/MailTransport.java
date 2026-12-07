package webapp.mail;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

/** Keeps the sender private so Boot's typed binding, startup validator and health checks cannot activate it. */
@Component
class MailTransport {
    private final JavaMailSenderImpl sender;
    private final boolean testConnection;
    private boolean checked;
    private boolean available;

    MailTransport(MailSettings settings) {
        JavaMailSenderImpl configured = null;
        boolean check = false;
        try {
            if (settings.transport.isPresent()) {
                var values = settings.transport.orElseThrow();
                configured = new JavaMailSenderImpl();
                configured.setHost(values.host);
                configured.setPort(values.port);
                configured.setUsername(values.username);
                configured.setPassword(values.password);
                configured.setProtocol("smtp");
                configured.setDefaultEncoding(StandardCharsets.UTF_8.name());
                Properties properties = new Properties();
                properties.setProperty("mail.smtp.auth", "true");
                properties.setProperty("mail.smtp.starttls.enable", "true");
                properties.setProperty("mail.smtp.starttls.required", "true");
                properties.setProperty("mail.smtp.connectiontimeout", Integer.toString(values.connectionTimeout));
                properties.setProperty("mail.smtp.timeout", Integer.toString(values.timeout));
                properties.setProperty("mail.smtp.writetimeout", Integer.toString(values.writeTimeout));
                properties.setProperty("mail.debug", "false");
                properties.setProperty("mail.debug.auth", "false");
                configured.setJavaMailProperties(properties);
                configured.getSession().setDebug(false);
                check = values.testConnection;
            }
        } catch (RuntimeException exception) {
            configured = null;
        }
        sender = configured;
        testConnection = check;
        available = sender != null;
    }

    /** Optional connection validation happens once, inside the worker, never during startup or health checks. */
    synchronized JavaMailSender sender() {
        if (!checked) {
            checked = true;
            if (available && testConnection) {
                try {
                    sender.testConnection();
                } catch (Exception exception) {
                    available = false;
                }
            }
        }
        return available ? sender : null;
    }
}
