package webapp.backup;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.support.SimpleTriggerContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseBackupTests {
    @Test
    void composeEnabledJobRunsAtOneUtc() {
        try (var context = context(Map.of("app.database-backup.enabled", "true"))) {
            var tasks = context.getBean(ScheduledAnnotationBeanPostProcessor.class).getScheduledTasks();
            assertThat(tasks).hasSize(1);
            CronTask task = (CronTask) tasks.iterator().next().getTask();
            assertThat(task.getExpression()).isEqualTo("0 0 1 * * *");
            assertThat(task.getTrigger().nextExecution(new SimpleTriggerContext(
                    Clock.fixed(Instant.parse("2026-12-09T00:59:59Z"), ZoneOffset.UTC))))
                    .isEqualTo(Instant.parse("2026-12-09T01:00:00Z"));
            assertThat(context.getBean("databaseBackupScheduler"))
                    .isNotSameAs(context.getBean("taskScheduler"));
        }
    }

    @Test
    void disabledOutsideComposeByDefault() {
        try (var context = context(Map.of())) {
            assertThat(context.getBeansOfType(DatabaseBackup.class)).isEmpty();
        }
    }

    @Test
    void bothExistingCleanupZonesMustMatch() {
        for (String setting : new String[] {"app.security.session-token-cleanup-zone",
                "app.security.password-reset-token-cleanup-zone"}) {
            assertThatThrownBy(() -> {
                try (var ignored = context(Map.of("app.database-backup.enabled", "true", setting, "Europe/Rome"))) {
                    // A mismatch must fail before starting a misleading schedule.
                }
            }).hasRootCauseInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void matchingZoneOverrideChangesTheTrigger() {
        try (var context = context(Map.of("app.database-backup.enabled", "true",
                "app.database-backup.zone", "Asia/Tokyo",
                "app.security.session-token-cleanup-zone", "Asia/Tokyo",
                "app.security.password-reset-token-cleanup-zone", "Asia/Tokyo"))) {
            var task = (CronTask) context.getBean(ScheduledAnnotationBeanPostProcessor.class)
                    .getScheduledTasks().iterator().next().getTask();
            assertThat(task.getTrigger().nextExecution(new SimpleTriggerContext(
                    Clock.fixed(Instant.parse("2026-12-09T15:59:59Z"), ZoneOffset.UTC))))
                    .isEqualTo(Instant.parse("2026-12-09T16:00:00Z"));
        }
    }

    private static AnnotationConfigApplicationContext context(Map<String, Object> properties) {
        var context = new AnnotationConfigApplicationContext();
        context.setEnvironment(new MockEnvironment());
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("backup-test", properties));
        context.register(Scheduling.class, DatabaseBackup.class);
        context.refresh();
        return context;
    }

    @EnableScheduling
    static class Scheduling { }
}
