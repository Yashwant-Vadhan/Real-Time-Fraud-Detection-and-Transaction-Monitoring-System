package com.frauddetection.transaction;

import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.TriggeredRuleSnapshot;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.repository.TransactionRepository;
import com.frauddetection.transaction.service.TransactionProcessingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real PostgreSQL concurrency integration tests verifying deterministic per-customer serialization
 * (row-level {@code FOR UPDATE}), non-blocking parallelism across different customers, and
 * HTTP 503 {@code PROCESSING_BUSY} mapping on lock timeout (T3-021, DESIGN §3.1, TECH_RULES §16.5).
 */
class ConcurrencyIT extends AbstractIntegrationTest {

    private static final int REPEATED_RUNS = 20;
    private static final int PARALLEL_REQUESTS_PER_RUN = 10;

    @Autowired
    private TransactionProcessingService transactionProcessingService;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;

    @Autowired
    private DataSource dataSource;

    @Test
    void parallelSameCustomerRequestsProduceIdenticalDeterministicOutcomesAcross20Runs() throws Exception {
        List<OutcomeSignature> expectedDistribution = List.of(
                new OutcomeSignature(0, "NORMAL", "APPROVED", List.of()),
                new OutcomeSignature(0, "NORMAL", "APPROVED", List.of()),
                new OutcomeSignature(25, "NORMAL", "APPROVED", List.of("REPEATED_TXN")),
                new OutcomeSignature(25, "NORMAL", "APPROVED", List.of("REPEATED_TXN")),
                new OutcomeSignature(25, "NORMAL", "APPROVED", List.of("REPEATED_TXN")),
                new OutcomeSignature(35, "SUSPICIOUS", "FLAGGED", List.of("HIGH_FREQUENCY", "REPEATED_TXN")),
                new OutcomeSignature(35, "SUSPICIOUS", "FLAGGED", List.of("HIGH_FREQUENCY", "REPEATED_TXN")),
                new OutcomeSignature(35, "SUSPICIOUS", "FLAGGED", List.of("HIGH_FREQUENCY", "REPEATED_TXN")),
                new OutcomeSignature(35, "SUSPICIOUS", "FLAGGED", List.of("HIGH_FREQUENCY", "REPEATED_TXN")),
                new OutcomeSignature(35, "SUSPICIOUS", "FLAGGED", List.of("HIGH_FREQUENCY", "REPEATED_TXN"))
        );

        ExecutorService pool = Executors.newFixedThreadPool(PARALLEL_REQUESTS_PER_RUN);
        try {
            List<OutcomeSignature> baselineRun = null;

            for (int run = 1; run <= REPEATED_RUNS; run++) {
                databaseCleaner.clean();
                TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                        .email("concurrent.run" + run + "@example.com")
                        .registeredLocation("Chennai")
                        .build());

                CountDownLatch allReady = new CountDownLatch(PARALLEL_REQUESTS_PER_RUN);
                CountDownLatch startGun = new CountDownLatch(1);
                List<Future<TransactionDetailResponse>> futures = new ArrayList<>(PARALLEL_REQUESTS_PER_RUN);

                for (int i = 0; i < PARALLEL_REQUESTS_PER_RUN; i++) {
                    futures.add(pool.submit(() -> {
                        allReady.countDown();
                        assertThat(startGun.await(10, TimeUnit.SECONDS)).isTrue();
                        return transactionProcessingService.process(new ProcessTransactionCommand(
                                customer.customerId(),
                                new BigDecimal("500.00"),
                                "Metro Mart",
                                TransactionType.UPI,
                                "Chennai",
                                TransactionSource.MANUAL));
                    }));
                }

                assertThat(allReady.await(10, TimeUnit.SECONDS)).isTrue();
                startGun.countDown();

                List<TransactionDetailResponse> responses = new ArrayList<>(PARALLEL_REQUESTS_PER_RUN);
                for (Future<TransactionDetailResponse> future : futures) {
                    responses.add(future.get(30, TimeUnit.SECONDS));
                }

                assertThat(transactionRepository.count())
                        .as("Run %d should persist all %d transactions", run, PARALLEL_REQUESTS_PER_RUN)
                        .isEqualTo(PARALLEL_REQUESTS_PER_RUN);

                List<OutcomeSignature> sortedOutcomes = responses.stream()
                        .map(ConcurrencyIT::toSignature)
                        .sorted(Comparator
                                .comparingInt(OutcomeSignature::riskScore)
                                .thenComparing(OutcomeSignature::classification)
                                .thenComparing(OutcomeSignature::status)
                                .thenComparing(s -> String.join(",", s.triggeredRules())))
                        .toList();

                assertThat(sortedOutcomes)
                        .as("Run %d outcome distribution must match deterministic expectation", run)
                        .isEqualTo(expectedDistribution);

                if (baselineRun == null) {
                    baselineRun = sortedOutcomes;
                } else {
                    assertThat(sortedOutcomes)
                            .as("Run %d must match baseline run 1 identically", run)
                            .isEqualTo(baselineRun);
                }

                // Verify exact monotonic observed counts persisted in risk_assessments (proving strict serialization)
                List<RiskAssessment> assessments = responses.stream()
                        .map(r -> riskAssessmentRepository.findByTransactionId(r.id()).orElseThrow())
                        .toList();
                assertThat(assessments).hasSize(PARALLEL_REQUESTS_PER_RUN);

                Map<String, List<Integer>> observedCountsByRule = assessments.stream()
                        .flatMap(a -> a.getTriggeredRules().stream())
                        .collect(Collectors.groupingBy(
                                TriggeredRuleSnapshot::ruleCode,
                                Collectors.mapping(
                                        r -> r.evidence().observedCount(),
                                        Collectors.toList())));

                assertThat(observedCountsByRule.get("REPEATED_TXN"))
                        .as("Run %d REPEATED_TXN observed counts", run)
                        .containsExactlyInAnyOrder(3, 4, 5, 6, 7, 8, 9, 10);
                assertThat(observedCountsByRule.get("HIGH_FREQUENCY"))
                        .as("Run %d HIGH_FREQUENCY observed counts", run)
                        .containsExactlyInAnyOrder(6, 7, 8, 9, 10);
            }
        } finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void differentCustomersProceedInParallelWhileAnotherCustomerLockIsHeld() throws Exception {
        TestDataBuilders.TestCustomer lockedCustomer = testData.insertCustomer(testData.user()
                .email("locked.customer@example.com")
                .registeredLocation("Chennai")
                .build());
        TestDataBuilders.TestCustomer customerB = testData.insertCustomer(testData.user()
                .email("parallel.b@example.com")
                .registeredLocation("Mumbai")
                .build());
        TestDataBuilders.TestCustomer customerC = testData.insertCustomer(testData.user()
                .email("parallel.c@example.com")
                .registeredLocation("Pune")
                .build());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try (Connection lockConn = dataSource.getConnection()) {
            lockConn.setAutoCommit(false);
            try (PreparedStatement ps = lockConn.prepareStatement(
                    "SELECT id FROM customer_profiles WHERE id = ? FOR UPDATE")) {
                ps.setObject(1, lockedCustomer.customerId());
                try (ResultSet rs = ps.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                }

                // While lockedCustomer's row lock is held, customerB and customerC must complete promptly
                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch go = new CountDownLatch(1);

                long startNanos = System.nanoTime();
                Future<TransactionDetailResponse> futB = pool.submit(() -> {
                    ready.countDown();
                    assertThat(go.await(5, TimeUnit.SECONDS)).isTrue();
                    return transactionProcessingService.process(new ProcessTransactionCommand(
                            customerB.customerId(),
                            new BigDecimal("450.00"),
                            "City Cafe",
                            TransactionType.CARD,
                            "Mumbai",
                            TransactionSource.MANUAL));
                });
                Future<TransactionDetailResponse> futC = pool.submit(() -> {
                    ready.countDown();
                    assertThat(go.await(5, TimeUnit.SECONDS)).isTrue();
                    return transactionProcessingService.process(new ProcessTransactionCommand(
                            customerC.customerId(),
                            new BigDecimal("650.00"),
                            "Green Grocer",
                            TransactionType.UPI,
                            "Pune",
                            TransactionSource.MANUAL));
                });

                assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
                go.countDown();

                TransactionDetailResponse resB = futB.get(5, TimeUnit.SECONDS);
                TransactionDetailResponse resC = futC.get(5, TimeUnit.SECONDS);
                long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

                assertThat(resB.status()).isEqualTo(TransactionStatus.APPROVED);
                assertThat(resC.status()).isEqualTo(TransactionStatus.APPROVED);
                assertThat(elapsedMs)
                        .as("Unrelated customers must not wait for lockedCustomer's 10s lock")
                        .isLessThan(5_000L);
            } finally {
                lockConn.rollback();
            }

            // Once lock is released, lockedCustomer can immediately process a transaction
            TransactionDetailResponse resA = transactionProcessingService.process(new ProcessTransactionCommand(
                    lockedCustomer.customerId(),
                    new BigDecimal("300.00"),
                    "Book Haven",
                    TransactionType.UPI,
                    "Chennai",
                    TransactionSource.MANUAL));
            assertThat(resA.status()).isEqualTo(TransactionStatus.APPROVED);
        } finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void heldLockTimeoutReturnsHttp503ProcessingBusyWithNoPartialPersistence() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("timeout.customer@example.com")
                .registeredLocation("Hyderabad")
                .build());
        String token = jwtHelper.tokenForCustomer(customer.userId());

        try (Connection lockConn = dataSource.getConnection()) {
            lockConn.setAutoCommit(false);
            try (PreparedStatement ps = lockConn.prepareStatement(
                    "SELECT id FROM customer_profiles WHERE id = ? FOR UPDATE")) {
                ps.setObject(1, customer.customerId());
                try (ResultSet rs = ps.executeQuery()) {
                    assertThat(rs.next()).isTrue();
                }

                String body = """
                        {
                          "amount": 250.00,
                          "merchantName": "Metro Mart",
                          "transactionType": "UPI",
                          "location": "Hyderabad"
                        }
                        """;

                mockMvc.perform(post("/api/v1/customer/transactions")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andExpect(status().isServiceUnavailable())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.status").value(503))
                        .andExpect(jsonPath("$.code").value("PROCESSING_BUSY"))
                        .andExpect(jsonPath("$.detail").isNotEmpty());
            } finally {
                lockConn.rollback();
            }
        }

        assertThat(transactionRepository.count()).isZero();
        Long assessmentCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM risk_assessments", Long.class);
        assertThat(assessmentCount).isZero();
    }

    private static OutcomeSignature toSignature(TransactionDetailResponse response) {
        List<String> triggeredCodes = response.riskAssessment() == null
                || response.riskAssessment().triggeredRules() == null
                ? List.of()
                : response.riskAssessment().triggeredRules().stream()
                .map(r -> r.ruleCode())
                .sorted()
                .toList();
        return new OutcomeSignature(
                response.riskScore(),
                response.riskClassification().name(),
                response.status().name(),
                triggeredCodes);
    }

    private record OutcomeSignature(
            int riskScore,
            String classification,
            String status,
            List<String> triggeredRules) {
    }
}
