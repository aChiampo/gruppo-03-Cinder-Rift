package webapp.battle;

import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.async.DeferredResult;
import tools.jackson.databind.json.JsonMapper;
import webapp.auth.UserProfile;
import webapp.pvp.BattleHistoryEntry;
import webapp.pvp.BattleHistoryService;
import webapp.pvp.NewBattleHistoryEntry;
import webapp.reward.BattleRewardContext;
import webapp.reward.BattleRewardMode;
import webapp.reward.BattleRewardOutcome;
import webapp.reward.BattleRewardParticipant;
import webapp.reward.BattleRewardService;
import webapp.reward.BattleRewardStatus;

/** Bounds preparation and the remote call together, and cleans up the HTTP-owned guard. */
@Service
public class BattleService {
    private static final Logger LOG = LoggerFactory.getLogger(BattleService.class);
    private final PostgresBattleGuard guards;
    private final BattleSnapshotService snapshots;
    private final BattleEngineClient engine;
    private final BattleHistoryService battleHistory;
    private final BattleRewardService battleRewards;
    private final PlatformTransactionManager transactions;
    private final JsonMapper json;
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("battle-deadline").factory());

    public BattleService(
            PostgresBattleGuard guards,
            BattleSnapshotService snapshots,
            BattleEngineClient engine,
            BattleHistoryService battleHistory,
            BattleRewardService battleRewards,
            PlatformTransactionManager transactions,
            JsonMapper json) {
        this.guards = guards;
        this.snapshots = snapshots;
        this.engine = engine;
        this.battleHistory = battleHistory;
        this.battleRewards = battleRewards;
        this.transactions = transactions;
        this.json = json;
    }

    public DeferredResult<Object> execute(UserProfile user, int deckId, String stageId, String path, BattleBudget budget) {
        var result = new DeferredResult<Object>(Math.max(1, budget.remaining().toMillis()));
        var execution = new Execution();
        Runnable timeout = () -> {
            result.setResult(BattleFailure.timeout().response(path));
            execution.close();
        };
        result.onTimeout(timeout);
        result.onError(ignored -> execution.close());
        result.onCompletion(execution::close);
        execution.alarm = timer.schedule(timeout, budget.remaining().toNanos(), TimeUnit.NANOSECONDS);
        execution.worker = workers.submit(() -> {
            try {
                PostgresBattleGuard.Handle guard = guards.acquire(user.id(), budget);
                if (!execution.attach(guard)) return;
                EngineBattleRequest payload = snapshots.prepare(user, deckId, budget);
                budget.remaining();
                BattleResponse engineResponse = engine.execute(stageId, payload, budget);
                budget.remaining();
                BattleResponse response = persistCompletedBattle(user, payload, engineResponse, budget);
                budget.remaining();
                result.setResult(response);
            } catch (webapp.locking.LockUnavailable unavailable) {
                var problem = org.springframework.http.ProblemDetail.forStatusAndDetail(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, unavailable.getMessage());
                problem.setProperty("code", "TEMPORARILY_UNAVAILABLE");
                problem.setInstance(java.net.URI.create(path));
                result.setResult(org.springframework.http.ResponseEntity.status(503).body(problem));
            } catch (BattleFailure expected) {
                result.setResult(expected.response(path));
            } catch (Exception unexpected) {
                // Do not expose SQL errors, engine bodies, or profile data to the caller.
                LOG.error("Battle request failed ({})", unexpected.getClass().getSimpleName());
                BattleFailure failure;
                try { budget.remaining(); failure = new BattleFailure(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Internal Server Error", "The battle request could not be completed."); }
                catch (BattleFailure expired) { failure = expired; }
                result.setResult(failure.response(path));
            }
        });
        return result;
    }

    private BattleResponse persistCompletedBattle(
            UserProfile user, EngineBattleRequest payload, BattleResponse response, BattleBudget budget) {
        BattleRewardOutcome outcome = switch (response.outcome()) {
            case "VICTORY" -> BattleRewardOutcome.WIN;
            case "DEFEAT" -> BattleRewardOutcome.LOSS;
            case "DRAW" -> BattleRewardOutcome.DRAW;
            default -> throw BattleFailure.integration();
        };
        NewBattleHistoryEntry historyCommand = new NewBattleHistoryEntry(
                "PVE",
                user.id(),
                null,
                outcome == BattleRewardOutcome.WIN ? user.id() : null,
                response.outcome(),
                json.valueToTree(payload.deck()),
                null,
                response.battleLog(),
                0);
        BattleRewardContext rewardContext = new BattleRewardContext(
                BattleRewardMode.PVE,
                BattleRewardStatus.COMPLETED,
                java.util.List.of(new BattleRewardParticipant(user.id(), outcome)));

        TransactionTemplate tx = new TransactionTemplate(transactions);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tx.setTimeout((int) Math.max(1, budget.remaining().toSeconds()));
        return tx.execute(status -> {
            BattleHistoryEntry saved = battleHistory.recordBattle(historyCommand);
            var rewards = battleRewards.award(saved.id(), rewardContext);
            if (rewards.size() != 1) {
                throw new IllegalStateException("A completed PvE battle must award exactly one user");
            }
            return response.withShardsAwarded(rewards.getFirst().amount());
        });
    }

    @PreDestroy
    public void stop() {
        timer.shutdownNow();
        workers.shutdownNow();
    }

    private static final class Execution {
        private boolean closed;
        private PostgresBattleGuard.Handle guard;
        private volatile Future<?> worker;
        private volatile ScheduledFuture<?> alarm;

        synchronized boolean attach(PostgresBattleGuard.Handle acquired) {
            if (closed) { acquired.close(); return false; }
            guard = acquired;
            return true;
        }

        synchronized void close() {
            if (closed) return;
            closed = true;
            if (alarm != null) alarm.cancel(false);
            if (worker != null) worker.cancel(true);
            if (guard != null) guard.close();
        }
    }
}
