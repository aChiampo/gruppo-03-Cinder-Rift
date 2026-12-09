package webapp.backup;

import java.io.IOException;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

/** Schedules the native export shipped in the same image as this application. */
@Component
@ConditionalOnProperty(name = "app.database-backup.enabled", havingValue = "true")
class DatabaseBackup {
    private static final Logger log = LoggerFactory.getLogger(DatabaseBackup.class);

    DatabaseBackup(
            @Value("${app.database-backup.zone:UTC}") String zone,
            @Value("${app.security.session-token-cleanup-zone:UTC}") String sessionZone,
            @Value("${app.security.password-reset-token-cleanup-zone:UTC}") String resetZone) {
        if (!ZoneId.of(zone).equals(ZoneId.of(sessionZone))
                || !ZoneId.of(zone).equals(ZoneId.of(resetZone))) {
            throw new IllegalArgumentException("Database backup and token cleanup timezones must match");
        }
        log.info("Database backups enabled; daily schedule timezone: {}", zone);
    }

    /** Keeps a long database export from delaying the existing token cleanups. */
    @Bean(name = "databaseBackupScheduler")
    static ThreadPoolTaskScheduler backupScheduler() {
        return scheduler("database-backup-");
    }

    /** Preserves the existing single-thread scheduler for other application jobs. */
    @Bean(name = "taskScheduler")
    static ThreadPoolTaskScheduler applicationScheduler() {
        return scheduler("application-scheduling-");
    }

    private static ThreadPoolTaskScheduler scheduler(String prefix) {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix(prefix);
        return scheduler;
    }

    @Scheduled(cron = "${app.database-backup.cron:0 0 1 * * *}",
            zone = "${app.database-backup.zone:UTC}", scheduler = "databaseBackupScheduler")
    void backUp() {
        Process process = null;
        try {
            process = new ProcessBuilder("/bin/bash", "/app/backup.sh").inheritIO().start();
            int result = process.waitFor();
            if (result != 0) {
                log.error("Database backup failed with exit code {}; check backup output", result);
            }
        } catch (IOException exception) {
            log.error("Unable to start the database backup process", exception);
        } catch (InterruptedException exception) {
            if (process != null) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
            Thread.currentThread().interrupt();
            log.warn("Database backup interrupted during application shutdown");
        }
    }
}
