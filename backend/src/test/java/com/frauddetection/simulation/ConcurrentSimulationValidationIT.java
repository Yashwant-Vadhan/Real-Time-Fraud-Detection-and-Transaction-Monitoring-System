package com.frauddetection.simulation;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.simulation.dto.AutoSimulationState;
import com.frauddetection.simulation.dto.AutoSimulationStatusResponse;
import com.frauddetection.simulation.dto.FraudScenarioRunResponse;
import com.frauddetection.simulation.service.AutoSimulationService;
import com.frauddetection.simulation.service.FraudScenarioService;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Validates concurrent automatic simulations (max 20 active, 21st rejected), concurrent fraud
 * scenarios, bounded scheduler thread count, Hikari connection release, and clean shutdown (T6-012).
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ConcurrentSimulationValidationIT extends AbstractIntegrationTest {

    @Autowired
    private AutoSimulationService autoSimulationService;

    @Autowired
    private FraudScenarioService fraudScenarioService;

    @Autowired
    private DataSource dataSource;

    @Test
    void enforces20ConcurrentRunLimitRunsScenariosConcurrentlyAndShutsDownCleanly() throws Exception {
        // Align MutableClock with wall-clock so ThreadPoolTaskScheduler's initial delay (+2 s) is in the future.
        mutableClock.setInstant(Instant.now());

        int maxConcurrent = 20;
        List<TestDataBuilders.TestCustomer> autoCustomers = new ArrayList<>(maxConcurrent + 1);
        for (int i = 0; i < maxConcurrent + 1; i++) {
            autoCustomers.add(testData.insertCustomer(testData.user()
                    .email("auto.conc." + i + "@example.test")
                    .registeredLocation("Chennai")
                    .build()));
        }

        // Start 20 concurrent automatic simulations (count=2, interval=2s)
        for (int i = 0; i < maxConcurrent; i++) {
            AutoSimulationStatusResponse status =
                    autoSimulationService.start(autoCustomers.get(i).customerId(), 2, 2);
            assertThat(status.state()).isEqualTo(AutoSimulationState.RUNNING);
        }

        // 21st concurrent simulation must be rejected with 409 SIMULATION_CAPACITY_REACHED
        UUID extraCustomerId = autoCustomers.get(maxConcurrent).customerId();
        assertThatThrownBy(() -> autoSimulationService.start(extraCustomerId, 2, 2))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SIMULATION_CAPACITY_REACHED);

        // Simultaneously run deterministic fraud scenarios across 6 distinct customers in parallel
        List<TestDataBuilders.TestCustomer> scenarioCustomers = new ArrayList<>(6);
        for (int i = 0; i < 6; i++) {
            scenarioCustomers.add(testData.insertCustomer(testData.user()
                    .email("scen.conc." + i + "@example.test")
                    .registeredLocation("Mumbai")
                    .build()));
        }

        List<String> scenarioCodes = List.of(
                "HIGH_VALUE",
                "REPEATED",
                "UNUSUAL_LOCATION",
                "HIGH_FREQUENCY",
                "COMBO_VALUE_LOCATION",
                "COMBO_ALL");

        try (ExecutorService pool = Executors.newFixedThreadPool(6)) {
            List<Callable<FraudScenarioRunResponse>> tasks = new ArrayList<>(6);
            for (int i = 0; i < 6; i++) {
                UUID custId = scenarioCustomers.get(i).customerId();
                String code = scenarioCodes.get(i);
                tasks.add(() -> fraudScenarioService.runScenario(custId, code));
            }
            List<Future<FraudScenarioRunResponse>> futures = pool.invokeAll(tasks);
            for (int i = 0; i < 6; i++) {
                FraudScenarioRunResponse res = futures.get(i).get();
                assertThat(res.scenarioCode()).isEqualTo(scenarioCodes.get(i));
                assertThat(res.expectedRulesTriggered()).isTrue();
            }
        }

        // Wait up to 15 s for all 20 auto-simulation runs to finish their 2 ticks
        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (System.nanoTime() < deadline) {
            long stillRunning = autoCustomers.subList(0, maxConcurrent).stream()
                    .map(c -> autoSimulationService.status(c.customerId()).state())
                    .filter(s -> s == AutoSimulationState.RUNNING)
                    .count();
            if (stillRunning == 0) {
                break;
            }
            Thread.sleep(200);
        }

        for (int i = 0; i < maxConcurrent; i++) {
            AutoSimulationStatusResponse status =
                    autoSimulationService.status(autoCustomers.get(i).customerId());
            assertThat(status.state()).isEqualTo(AutoSimulationState.COMPLETED);
            assertThat(status.generated()).isEqualTo(2);
            assertThat(status.lastError()).isNull();
        }

        // Verify bounded auto-sim thread count (<= 20)
        long autoSimThreadsBeforeShutdown = Thread.getAllStackTraces().keySet().stream()
                .filter(t -> t.getName().startsWith("auto-sim-") && t.isAlive())
                .count();
        assertThat(autoSimThreadsBeforeShutdown).isLessThanOrEqualTo(maxConcurrent);

        // Trigger clean shutdown and verify no thread or Hikari connection leaks
        autoSimulationService.shutdown();

        long threadDeadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        long liveAutoSimThreads;
        do {
            liveAutoSimThreads = Thread.getAllStackTraces().keySet().stream()
                    .filter(t -> t.getName().startsWith("auto-sim-") && t.isAlive())
                    .count();
            if (liveAutoSimThreads == 0) {
                break;
            }
            Thread.sleep(100);
        } while (System.nanoTime() < threadDeadline);

        assertThat(liveAutoSimThreads).isZero();

        if (dataSource instanceof HikariDataSource hikari) {
            HikariPoolMXBean poolBean = hikari.getHikariPoolMXBean();
            assertThat(poolBean.getActiveConnections()).isZero();
            assertThat(poolBean.getThreadsAwaitingConnection()).isZero();
        }
    }
}
