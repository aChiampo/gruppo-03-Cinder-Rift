package webapp.mail;

import java.io.IOException;
import java.io.UncheckedIOException;

import org.springframework.core.io.support.ResourcePropertySource;
import org.springframework.mock.env.MockEnvironment;

final class MailTestSettings {
    static MockEnvironment environment() {
        MockEnvironment environment = new MockEnvironment();
        try {
            environment.getPropertySources().addLast(new ResourcePropertySource("classpath:application.properties"));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return environment.withProperty("spring.mail.host", "smtp.example.invalid")
                .withProperty("spring.mail.port", "587")
                .withProperty("spring.mail.username", "sender@example.invalid")
                .withProperty("spring.mail.password", "test-only-password")
                .withProperty("app.mail.from", "sender@example.invalid")
                .withProperty("app.mail.password-reset-url", "https://example.invalid/reset");
    }
}
