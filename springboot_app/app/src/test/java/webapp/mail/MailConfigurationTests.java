package webapp.mail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.support.ResourcePropertySource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import webapp.AppApplication;

import static org.assertj.core.api.Assertions.assertThat;

class MailConfigurationTests {
    @Test
    void missingSettingsDoNotPreventStartupAndDoNotCreateASenderBean() {
        runner().run(context -> {
            assertThat(context).hasNotFailed().doesNotHaveBean(JavaMailSender.class);
            assertThat(context.getBean(MailTransport.class).sender()).isNull();
        });
        assertThat(AppApplication.class.getAnnotation(SpringBootApplication.class).excludeName()).contains(
                "org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration",
                "org.springframework.boot.mail.autoconfigure.MailSenderValidatorAutoConfiguration",
                "org.springframework.boot.mail.autoconfigure.MailHealthContributorAutoConfiguration");
    }

    @Test
    void validConfigurationUsesTlsTimeoutsAndDisablesSmtpDebug() {
        var settings = new MailSettings(MailTestSettings.environment());
        var sender = (JavaMailSenderImpl) new MailTransport(settings).sender();
        assertThat(sender).isNotNull();
        assertThat(sender.getHost()).isEqualTo("smtp.example.invalid");
        assertThat(sender.getPort()).isEqualTo(587);
        assertThat(sender.getSession().getDebug()).isFalse();
        assertThat(sender.getJavaMailProperties()).containsEntry("mail.smtp.starttls.required", "true")
                .containsEntry("mail.smtp.connectiontimeout", "5000")
                .containsEntry("mail.smtp.timeout", "5000").containsEntry("mail.smtp.writetimeout", "5000");
    }

    @ParameterizedTest
    @CsvSource({"spring.mail.port,invalid", "spring.mail.port,0", "spring.mail.port,65536",
            "spring.mail.username,not-an-address", "app.mail.from,Name <sender@example.invalid>",
            "spring.mail.protocol,imap", "spring.mail.host,https://smtp.example.invalid",
            "spring.mail.host,smtp..example.invalid", "spring.mail.host,-smtp.example.invalid",
            "spring.mail.test-connection,perhaps", "spring.mail.properties.mail.smtp.auth,false",
            "spring.mail.properties.mail.smtp.timeout,-1", "spring.mail.properties.mail.smtp.writetimeout,NaN",
            "spring.mail.properties.mail.smtp.connectiontimeout,0",
            "spring.mail.properties.mail.smtp.starttls.enable,false",
            "spring.mail.properties.mail.smtp.starttls.required,false"})
    void invalidTransportIsDisabledWithoutFailingTheContext(String key, String value) {
        runner().withInitializer(context -> context.getEnvironment().getPropertySources()
                .addFirst(MailTestSettings.environment().withProperty(key, value)
                        .getPropertySources().get("mockProperties")))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(MailSettings.class).transport).isEmpty();
                    assertThat(context.getBean(MailTransport.class).sender()).isNull();
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not a URL", "javascript:alert(1)", "https://example.invalid/reset#old",
            "https://user:pass@example.invalid/reset", "https://example.invalid/reset?token=old",
            "https://example.invalid/reset?%74oken=old",
            "https://example.invalid/reset?lang=it&token=old", "https://example.invalid:99999/reset"})
    void invalidResetUrlDisablesOnlyRecovery(String url) {
        var settings = new MailSettings(MailTestSettings.environment().withProperty("app.mail.password-reset-url", url));
        assertThat(settings.passwordResetUrl).isEmpty();
        assertThat(settings.transport).isPresent();
        assertThat(new MailTransport(settings).sender()).isNotNull();
    }

    @Test
    void unresolvableValuesAreIsolatedFromStartup() {
        var environment = MailTestSettings.environment().withProperty("spring.mail.port", "${missing.number}");
        assertThat(new MailSettings(environment).transport).isEmpty();
    }

    @Test
    void optionalConnectionFailureIsDeferredAndDisablesDeliveryWithoutRetry() throws Exception {
        try (var socket = new java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress());
                var server = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            socket.setSoTimeout(5000);
            var accepted = new java.util.concurrent.atomic.AtomicBoolean();
            var connection = server.submit(() -> {
                try (var client = socket.accept()) {
                    accepted.set(true);
                    client.getOutputStream().write("421 Test SMTP unavailable\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                }
                return true;
            });
            var settings = new MailSettings(MailTestSettings.environment()
                    .withProperty("spring.mail.host", "localhost")
                    .withProperty("spring.mail.port", Integer.toString(socket.getLocalPort()))
                    .withProperty("spring.mail.test-connection", "true"));
            var transport = new MailTransport(settings);
            assertThat(accepted).isFalse();
            assertThat(transport.sender()).isNull();
            assertThat(connection.get(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThat(transport.sender()).isNull();
        }
    }

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
                .withInitializer(context -> context.getEnvironment().getPropertySources()
                        .addLast(defaultProperties()))
                .withUserConfiguration(MailConfiguration.class, MailTransport.class);
    }

    private ResourcePropertySource defaultProperties() {
        try {
            return new ResourcePropertySource("classpath:application.properties");
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }
}
