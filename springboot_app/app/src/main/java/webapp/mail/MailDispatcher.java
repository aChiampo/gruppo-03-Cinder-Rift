package webapp.mail;

import java.time.Instant;
import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Captures immutable values in memory and submits mail only following a successful transaction commit. */
@Service
public class MailDispatcher {
    private final EmailSenderService sender;
    private final Executor executor;

    MailDispatcher(EmailSenderService sender, @Qualifier("mailExecutor") Executor executor) {
        this.sender = sender;
        this.executor = executor;
    }

    /** Schedules the single registration and welcome message after commit. */
    public void welcome(String recipient, String nickname) {
        afterCommit(() -> sender.welcome(recipient, nickname));
    }

    /** Keeps the raw token only in the transient task; expiry is captured at token creation. */
    public void passwordReset(String recipient, String nickname, String token, Instant expiresAt) {
        afterCommit(() -> sender.passwordReset(recipient, nickname, token, expiresAt));
    }

    /** Schedules confirmation after password replacement and session revocation commit. */
    public void passwordChanged(String recipient, String nickname) {
        afterCommit(() -> sender.passwordChanged(recipient, nickname));
    }

    private void afterCommit(Runnable work) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    executor.execute(() -> {
                        try {
                            work.run();
                        } catch (Exception exception) {
                            // Do not hand mail failures or sensitive payloads to an uncaught-exception logger.
                        }
                    });
                } catch (RuntimeException exception) {
                    // Rejection and shutdown drop the task without blocking or changing the committed response.
                }
            }
        });
    }
}
