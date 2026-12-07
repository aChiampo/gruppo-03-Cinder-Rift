package webapp.mail;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class MailDispatcherTests {
    private final EmailSenderService sender = mock(EmailSenderService.class);
    private final TransactionTemplate transaction = new TransactionTemplate(new TestTransactionManager());

    @Test
    void workIsSubmittedOnlyAfterCommitAndNeverOnRollbackOrWithoutATransaction() {
        List<Runnable> jobs = new ArrayList<>();
        var dispatcher = new MailDispatcher(sender, jobs::add);
        dispatcher.welcome("player@example.invalid", "Player");
        assertThat(jobs).isEmpty();
        transaction.executeWithoutResult(status -> {
            dispatcher.welcome("player@example.invalid", "Player");
            assertThat(jobs).isEmpty();
            verifyNoInteractions(sender);
        });
        assertThat(jobs).hasSize(1);
        verifyNoInteractions(sender);
        jobs.removeFirst().run();
        verify(sender).welcome("player@example.invalid", "Player");
        transaction.executeWithoutResult(status -> {
            dispatcher.passwordChanged("player@example.invalid", "Player");
            status.setRollbackOnly();
        });
        assertThat(jobs).isEmpty();
        verifyNoMoreInteractions(sender);
    }

    @Test
    void rejectionAndWorkerExceptionsDoNotEscapeCommittedOperation() {
        var rejected = new MailDispatcher(sender, job -> { throw new RejectedExecutionException(); });
        assertThatCode(() -> transaction.executeWithoutResult(status -> rejected.welcome("a@b.invalid", "Player")))
                .doesNotThrowAnyException();
        verifyNoInteractions(sender);
        List<Runnable> jobs = new ArrayList<>();
        var worker = new MailDispatcher(sender, jobs::add);
        doThrow(new IllegalStateException("test failure")).when(sender).welcome("a@b.invalid", "Player");
        transaction.executeWithoutResult(status -> worker.welcome("a@b.invalid", "Player"));
        assertThatCode(() -> jobs.getFirst().run()).doesNotThrowAnyException();
        verify(sender, times(1)).welcome("a@b.invalid", "Player");
    }

    @Test
    void blockedWorkerDoesNotDelayCommitReturn() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(invocation -> {
            started.countDown();
            assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
            return null;
        }).when(sender).welcome("a@b.invalid", "Player");
        try (var worker = Executors.newSingleThreadExecutor(); var request = Executors.newSingleThreadExecutor()) {
            var dispatcher = new MailDispatcher(sender, worker);
            try {
                var response = request.submit(() -> transaction.execute(status -> {
                    dispatcher.welcome("a@b.invalid", "Player");
                    return "committed";
                }));
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                assertThat(response.get(5, TimeUnit.SECONDS)).isEqualTo("committed");
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void productionExecutorIsBoundedAndDropsInsteadOfRunningOnTheCaller() throws Exception {
        var executor = new MailConfiguration().mailExecutor();
        var started = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        Runnable blocked = () -> {
            started.countDown();
            try { release.await(10, TimeUnit.SECONDS); } catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
        };
        try {
            executor.execute(blocked);
            executor.execute(blocked);
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            for (int i = 0; i < 128; i++) { executor.execute(() -> {}); }
            assertThatThrownBy(() -> executor.execute(() -> fail("Rejected work must not run")))
                    .isInstanceOf(RejectedExecutionException.class);
            assertThat(executor.shutdownNow()).hasSize(128);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private static class TestTransactionManager extends AbstractPlatformTransactionManager {
        @Override protected Object doGetTransaction() { return new Object(); }
        @Override protected void doBegin(Object transaction, org.springframework.transaction.TransactionDefinition definition) {}
        @Override protected void doCommit(DefaultTransactionStatus status) {}
        @Override protected void doRollback(DefaultTransactionStatus status) {}
    }
}
