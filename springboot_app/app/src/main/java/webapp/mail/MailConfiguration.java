package webapp.mail;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
class MailConfiguration {
    @Bean
    MailSettings mailSettings(Environment environment) {
        return new MailSettings(environment);
    }

    @Bean(name = "mailExecutor", destroyMethod = "shutdownNow")
    ThreadPoolExecutor mailExecutor() {
        // Never run rejected mail on a request thread; queued work is intentionally lost at shutdown.
        return new ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(128),
                Thread.ofPlatform().daemon().name("mail-", 0).factory(), new ThreadPoolExecutor.AbortPolicy());
    }
}
