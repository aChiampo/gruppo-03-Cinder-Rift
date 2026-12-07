package webapp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

// Mail configuration must remain optional even when its values cannot be bound.
@SpringBootApplication(excludeName = {
        "org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration",
        "org.springframework.boot.mail.autoconfigure.MailSenderValidatorAutoConfiguration",
        "org.springframework.boot.mail.autoconfigure.MailHealthContributorAutoConfiguration"})
@EnableScheduling
public class AppApplication {

	public static void main(String[] args) {
		SpringApplication.run(AppApplication.class, args);
	}

}
