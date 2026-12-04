package com.frauddetection.simulation.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.customer.service.CustomerSimulationControlPort;
import com.frauddetection.simulation.dto.AutoSimulationState;
import com.frauddetection.simulation.dto.AutoSimulationStatusResponse;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.service.TransactionProcessingService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

/**
 * Manages bounded in-memory automatic transaction simulation runs per customer (DESIGN §7.4).
 */
@Service
public class AutoSimulationService implements CustomerSimulationControlPort {

    private static final Logger log = LoggerFactory.getLogger(AutoSimulationService.class);

    private final SimulationProperties properties;
    private final SimulationCapService capService;
    private final SyntheticTransactionGenerator generator;
    private final TransactionProcessingService processingService;
    private final CustomerQueryService customerQueryService;
    private final UserQueryService userQueryService;
    private final AuditService auditService;
    private final Clock clock;
    private final ThreadPoolTaskScheduler scheduler;
    private final ConcurrentHashMap<UUID, RunState> runs = new ConcurrentHashMap<>();

    @Autowired
    public AutoSimulationService(
            SimulationProperties properties,
            SimulationCapService capService,
            SyntheticTransactionGenerator generator,
            TransactionProcessingService processingService,
            CustomerQueryService customerQueryService,
            UserQueryService userQueryService,
            AuditService auditService,
            Clock clock) {
        this(properties, capService, generator, processingService, customerQueryService,
                userQueryService, auditService, clock, createScheduler(properties.getMaxConcurrentRuns()));
    }

    AutoSimulationService(
            SimulationProperties properties,
            SimulationCapService capService,
            SyntheticTransactionGenerator generator,
            TransactionProcessingService processingService,
            CustomerQueryService customerQueryService,
            UserQueryService userQueryService,
            AuditService auditService,
            Clock clock,
            ThreadPoolTaskScheduler scheduler) {
        this.properties = properties;
        this.capService = capService;
        this.generator = generator;
        this.processingService = processingService;
        this.customerQueryService = customerQueryService;
        this.userQueryService = userQueryService;
        this.auditService = auditService;
        this.clock = clock;
        this.scheduler = scheduler;
    }

    private static ThreadPoolTaskScheduler createScheduler(int poolSize) {
        ThreadPoolTaskScheduler taskScheduler = new ThreadPoolTaskScheduler();
        taskScheduler.setPoolSize(poolSize);
        taskScheduler.setThreadNamePrefix("auto-sim-");
        taskScheduler.setDaemon(true);
        taskScheduler.initialize();
        return taskScheduler;
    }

    /**
     * Starts an automatic simulation run for {@code customerId}, enforcing bounds, concurrency, and per-customer cap.
     */
    public AutoSimulationStatusResponse start(UUID customerId, Integer count, Integer intervalSeconds) {
        int effectiveCount = count != null ? count : properties.getDefaultCount();
        int effectiveInterval = intervalSeconds != null ? intervalSeconds : properties.getDefaultIntervalSeconds();
        validateParameters(effectiveCount, effectiveInterval);

        RunState existing = runs.get(customerId);
        if (existing != null && existing.state == AutoSimulationState.RUNNING) {
            throw new ApiException(ErrorCode.SIMULATION_ALREADY_RUNNING, "An automatic simulation is already running.");
        }

        long activeCount = runs.values().stream()
                .filter(r -> r.state == AutoSimulationState.RUNNING)
                .count();
        if (activeCount >= properties.getMaxConcurrentRuns()) {
            throw new ApiException(
                    ErrorCode.SIMULATION_CAPACITY_REACHED,
                    "Maximum concurrent simulation runs (" + properties.getMaxConcurrentRuns() + ") reached.");
        }

        capService.ensureCapacityAvailable(customerId, effectiveCount);

        CustomerQueryService.CustomerSummaryView customer = customerQueryService.findSummaryByCustomerId(customerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer profile not found."));
        UserQueryService.UserSummaryView user = userQueryService.findById(customer.userId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User account not found."));

        RunState run = new RunState(
                customer.userId(),
                user.email(),
                customer.registeredLocation(),
                effectiveCount,
                effectiveInterval,
                clock.instant());
        runs.put(customerId, run);

        ScheduledFuture<?> future = scheduler.scheduleWithFixedDelay(
                () -> executeTick(customerId, run),
                clock.instant().plusSeconds(effectiveInterval),
                Duration.ofSeconds(effectiveInterval));
        run.future = future;

        auditService.record(
                AuditAction.SIMULATION_STARTED,
                customer.userId(),
                user.email(),
                user.role(),
                "CUSTOMER",
                customerId.toString(),
                Map.of("count", effectiveCount, "intervalSeconds", effectiveInterval));

        return run.toResponse();
    }

    /**
     * Stops an active automatic simulation run for {@code customerId}.
     */
    public AutoSimulationStatusResponse stop(UUID customerId) {
        RunState run = runs.get(customerId);
        if (run == null) {
            return AutoSimulationStatusResponse.idle();
        }
        synchronized (run) {
            if (run.state == AutoSimulationState.RUNNING) {
                finishRun(run, AutoSimulationState.STOPPED, null);
                auditStop(customerId, run, "MANUAL_STOP");
            }
            return run.toResponse();
        }
    }

    /**
     * Stops an active automatic simulation run for {@code customerId} when the account is disabled.
     */
    @Override
    public void stopIfRunning(UUID customerId) {
        RunState run = runs.get(customerId);
        if (run == null) {
            return;
        }
        synchronized (run.lock) {
            if (run.state == AutoSimulationState.RUNNING) {
                finishRun(run, AutoSimulationState.STOPPED, "Customer account disabled.");
                auditStop(customerId, run, "ACCOUNT_DISABLED");
            }
        }
    }

    /**
     * Returns the current automatic simulation status for {@code customerId}.
     */
    public AutoSimulationStatusResponse status(UUID customerId) {
        RunState run = runs.get(customerId);
        return run != null ? run.toResponse() : AutoSimulationStatusResponse.idle();
    }

    /**
     * Cancels all active runs and shuts down the scheduler on application shutdown.
     */
    @PreDestroy
    public void shutdown() {
        runs.values().forEach(run -> {
            synchronized (run.lock) {
                if (run.state == AutoSimulationState.RUNNING) {
                    finishRun(run, AutoSimulationState.STOPPED, "Application shutdown.");
                }
            }
        });
        scheduler.shutdown();
    }

    void executeTick(UUID customerId, RunState run) {
        synchronized (run.lock) {
            if (run.state != AutoSimulationState.RUNNING) {
                return;
            }
            if (run.generated >= run.requested) {
                finishRun(run, AutoSimulationState.COMPLETED, null);
                auditStop(customerId, run, "COMPLETED");
                return;
            }
            try {
                boolean enabled = userQueryService.findById(run.userId)
                        .map(UserQueryService.UserSummaryView::enabled)
                        .orElse(false);
                if (!enabled) {
                    finishRun(run, AutoSimulationState.STOPPED, "Customer account is disabled.");
                    auditStop(customerId, run, "ACCOUNT_DISABLED");
                    return;
                }
                if (capService.remainingCapacity(customerId) <= 0) {
                    finishRun(run, AutoSimulationState.STOPPED, "Customer simulated transaction cap reached.");
                    auditStop(customerId, run, "CAP_REACHED");
                    return;
                }
                ProcessTransactionCommand cmd = generator.generate(
                        customerId, run.registeredLocation, List.of(run.registeredLocation));
                processingService.process(cmd);
                run.generated++;

                if (run.generated >= run.requested) {
                    finishRun(run, AutoSimulationState.COMPLETED, null);
                    auditStop(customerId, run, "COMPLETED");
                }
            } catch (Exception ex) {
                log.warn("Auto-simulation tick failed for customer {}: {}", customerId, ex.getMessage());
                finishRun(run, AutoSimulationState.STOPPED, "Simulation stopped due to processing error.");
                auditStop(customerId, run, "ERROR");
            }
        }
    }

    private void validateParameters(int count, int intervalSeconds) {
        if (count < 1 || count > properties.getMaxAutoCount()) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "count must be between 1 and " + properties.getMaxAutoCount() + ".");
        }
        if (intervalSeconds < properties.getMinIntervalSeconds()
                || intervalSeconds > properties.getMaxIntervalSeconds()) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "intervalSeconds must be between " + properties.getMinIntervalSeconds()
                            + " and " + properties.getMaxIntervalSeconds() + ".");
        }
    }

    private void finishRun(RunState run, AutoSimulationState terminalState, String error) {
        run.state = terminalState;
        run.finishedAt = clock.instant();
        run.lastError = error;
        if (run.future != null) {
            run.future.cancel(false);
        }
    }

    private void auditStop(UUID customerId, RunState run, String reason) {
        auditService.record(
                AuditAction.SIMULATION_STOPPED,
                run.userId,
                run.userEmail,
                "CUSTOMER",
                "CUSTOMER",
                customerId.toString(),
                Map.of("reason", reason, "generated", run.generated));
    }

    static final class RunState {
        final Object lock = new Object();
        final UUID userId;
        final String userEmail;
        final String registeredLocation;
        final int requested;
        final int intervalSeconds;
        final Instant startedAt;
        volatile AutoSimulationState state = AutoSimulationState.RUNNING;
        volatile int generated = 0;
        volatile Instant finishedAt;
        volatile String lastError;
        volatile ScheduledFuture<?> future;

        RunState(
                UUID userId,
                String userEmail,
                String registeredLocation,
                int requested,
                int intervalSeconds,
                Instant startedAt) {
            this.userId = userId;
            this.userEmail = userEmail;
            this.registeredLocation = registeredLocation;
            this.requested = requested;
            this.intervalSeconds = intervalSeconds;
            this.startedAt = startedAt;
        }

        AutoSimulationStatusResponse toResponse() {
            synchronized (lock) {
                return new AutoSimulationStatusResponse(
                        state,
                        requested,
                        generated,
                        intervalSeconds,
                        startedAt,
                        finishedAt,
                        lastError);
            }
        }
    }
}
