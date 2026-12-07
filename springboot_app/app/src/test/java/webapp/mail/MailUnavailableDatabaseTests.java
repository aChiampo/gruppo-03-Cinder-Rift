package webapp.mail;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import webapp.AppApplication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Proves the complete Boot application and health endpoint tolerate malformed optional mail properties. */
@SpringBootTest(classes = AppApplication.class, properties = {
        "app.security.session-token-cleanup-cron=-", "app.security.password-reset-token-cleanup-cron=-",
        "spring.mail.host=smtp.example.invalid", "spring.mail.port=not-a-number",
        "spring.mail.test-connection=not-a-boolean", "spring.mail.properties.mail.smtp.timeout=invalid",
        "app.mail.password-reset-url=not a URL"})
class MailUnavailableDatabaseTests {
    @Autowired private MailSettings settings;
    @Autowired private MailTransport transport;
    @Autowired private WebApplicationContext context;

    @Test
    void malformedMailDoesNotBreakStartupHealthOrTheGenericRecoveryResponse() throws Exception {
        assertThat(settings.transport).isEmpty();
        assertThat(settings.passwordResetUrl).isEmpty();
        assertThat(transport.sender()).isNull();
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(post("/api/auth/password-reset-requests").with(csrf())
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"email\":\"unknown-mail-test@example.invalid\"}"))
                .andExpect(status().isAccepted());
    }
}
