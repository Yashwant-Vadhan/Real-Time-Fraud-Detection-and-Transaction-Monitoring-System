package com.frauddetection.auth;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.investigation.service.InvestigationService;
import com.frauddetection.notification.domain.Notification;
import com.frauddetection.notification.service.NotificationService;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Table-driven authorization matrix across every DESIGN §10 endpoint against
 * anonymous, customer A, customer B, and admin callers per DESIGN §10.6 (T4-017).
 * Includes a completeness check against {@link RequestMappingHandlerMapping}.
 */
class AuthorizationMatrixIT extends AbstractIntegrationTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;
    @Autowired
    private AlertService alertService;
    @Autowired
    private NotificationService notificationService;
    @Autowired
    private InvestigationService investigationService;

    private record EndpointKey(HttpMethod method, String pattern) {
    }

    private record MatrixRow(
            HttpMethod method,
            String pattern,
            Supplier<String> resolvedPath,
            Supplier<String> bodySupplier,
            int anonStatus,
            int custAStatus,
            int custBStatus,
            int adminStatus
    ) {
        EndpointKey key() {
            return new EndpointKey(method, pattern);
        }
    }

    @Test
    void everyEndpointInDesignSection10IsCoveredAndEnforcesAuthorizationMatrix() throws Exception {
        UUID adminId = testData.insertUser(testData.user()
                .admin().email("adm.matrix@example.test").build());
        TestDataBuilders.TestCustomer customerA = testData.insertCustomer(testData.user()
                .name("Customer Alpha").email("alpha.matrix@example.test").registeredLocation("Chennai").build());
        TestDataBuilders.TestCustomer customerB = testData.insertCustomer(testData.user()
                .name("Customer Beta").email("beta.matrix@example.test").registeredLocation("Mumbai").build());

        String headerA = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerA.userId()));
        String headerB = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerB.userId()));
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        Instant now = clock.instant();
        UUID txAId = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txAId, customerA.customerId(), new BigDecimal("60000.00"), "Matrix Mart",
                TransactionType.CARD, "Delhi", now, TransactionStatus.BLOCKED, 70,
                com.frauddetection.transaction.domain.RiskClassification.HIGH_RISK,
                TransactionSource.MANUAL, now));
        RiskAssessment assessmentA = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(), txAId, (short) 70, 70, RiskClassification.HIGH_RISK,
                List.of(), "Blocked",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        FraudAlert alertA = alertService.createFor(
                txAId, customerA.customerId(), assessmentA.getId(), (short) 70, RiskClassification.HIGH_RISK);
        Notification notifA = notificationService.createFor(
                customerA.customerId(), alertA.getId(), txAId, RiskClassification.HIGH_RISK,
                new BigDecimal("60000.00"), "Matrix Mart");
        UUID caseAId = investigationService.changeStatus(
                alertA.getId(), adminId, InvestigationStatus.CONFIRMED_FRAUD,
                "Confirmed fraud in matrix setup.", null).fraudCase().id();

        // Second open alert specifically for testing POST /admin/alerts/{id}/status by admin
        UUID txA2Id = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txA2Id, customerA.customerId(), new BigDecimal("35000.00"), "Matrix Mart 2",
                TransactionType.CARD, "Delhi", now.minusSeconds(30), TransactionStatus.FLAGGED, 45,
                com.frauddetection.transaction.domain.RiskClassification.SUSPICIOUS,
                TransactionSource.MANUAL, now.minusSeconds(30)));
        RiskAssessment assessmentA2 = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(), txA2Id, (short) 45, 45, RiskClassification.SUSPICIOUS,
                List.of(), "Flagged",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now.minusSeconds(30)));
        FraudAlert openAlertA = alertService.createFor(
                txA2Id, customerA.customerId(), assessmentA2.getId(), (short) 45, RiskClassification.SUSPICIOUS);

        AtomicInteger regSeq = new AtomicInteger();
        Supplier<String> uniqueRegisterBody = () -> String.format("""
                {
                  "name": "Matrix Reg",
                  "email": "reg.%d@example.test",
                  "password": "ValidPassword123!",
                  "registeredLocation": "Chennai"
                }
                """, regSeq.incrementAndGet());

        String loginBody = String.format("""
                { "email": "%s", "password": "%s" }
                """, customerA.email(), customerA.rawPassword());

        List<MatrixRow> matrix = List.of(
                // Public & Auth
                new MatrixRow(HttpMethod.POST, "/api/v1/auth/register", () -> "/api/v1/auth/register",
                        uniqueRegisterBody, 201, 201, 201, 201),
                new MatrixRow(HttpMethod.POST, "/api/v1/auth/login", () -> "/api/v1/auth/login",
                        () -> loginBody, 200, 200, 200, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/auth/me", () -> "/api/v1/auth/me",
                        null, 401, 200, 200, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/reference/locations", () -> "/api/v1/reference/locations",
                        null, 200, 200, 200, 200),

                // Customer endpoints (ROLE_CUSTOMER)
                new MatrixRow(HttpMethod.GET, "/api/v1/customer/profile", () -> "/api/v1/customer/profile",
                        null, 401, 200, 200, 403),
                new MatrixRow(HttpMethod.GET, "/api/v1/customer/overview", () -> "/api/v1/customer/overview",
                        null, 401, 200, 200, 403),
                new MatrixRow(HttpMethod.POST, "/api/v1/customer/transactions", () -> "/api/v1/customer/transactions",
                        () -> """
                                { "amount": 250.00, "merchantName": "Tea Shop", "transactionType": "UPI", "location": "Chennai" }
                                """,
                        401, 201, 201, 403),
                new MatrixRow(HttpMethod.GET, "/api/v1/customer/transactions", () -> "/api/v1/customer/transactions",
                        null, 401, 200, 200, 403),
                new MatrixRow(HttpMethod.GET, "/api/v1/customer/transactions/{transactionId}",
                        () -> "/api/v1/customer/transactions/" + txAId,
                        null, 401, 200, 404, 403),
                new MatrixRow(HttpMethod.GET, "/api/v1/customer/alerts", () -> "/api/v1/customer/alerts",
                        null, 401, 200, 200, 403),
                new MatrixRow(HttpMethod.GET, "/api/v1/customer/alerts/{alertId}",
                        () -> "/api/v1/customer/alerts/" + alertA.getId(),
                        null, 401, 200, 404, 403),
                new MatrixRow(HttpMethod.GET, "/api/v1/customer/notifications", () -> "/api/v1/customer/notifications",
                        null, 401, 200, 200, 403),
                new MatrixRow(HttpMethod.POST, "/api/v1/customer/notifications/{id}/read",
                        () -> "/api/v1/customer/notifications/" + notifA.getId() + "/read",
                        null, 401, 204, 404, 403),
                new MatrixRow(HttpMethod.POST, "/api/v1/customer/notifications/read-all",
                        () -> "/api/v1/customer/notifications/read-all",
                        null, 401, 204, 204, 403),
                new MatrixRow(HttpMethod.GET, "/api/v1/customer/simulator/limits",
                        () -> "/api/v1/customer/simulator/limits",
                        null, 401, 200, 200, 403),
                new MatrixRow(HttpMethod.POST, "/api/v1/customer/simulator/auto/start",
                        () -> "/api/v1/customer/simulator/auto/start",
                        () -> """
                                { "count": 1, "intervalMs": 5000 }
                                """,
                        401, 202, 202, 403),
                new MatrixRow(HttpMethod.POST, "/api/v1/customer/simulator/auto/stop",
                        () -> "/api/v1/customer/simulator/auto/stop",
                        null, 401, 200, 200, 403),
                new MatrixRow(HttpMethod.GET, "/api/v1/customer/simulator/auto/status",
                        () -> "/api/v1/customer/simulator/auto/status",
                        null, 401, 200, 200, 403),
                new MatrixRow(HttpMethod.GET, "/api/v1/customer/simulator/scenarios",
                        () -> "/api/v1/customer/simulator/scenarios",
                        null, 401, 200, 200, 403),
                new MatrixRow(HttpMethod.POST, "/api/v1/customer/simulator/scenarios/{scenarioCode}/run",
                        () -> "/api/v1/customer/simulator/scenarios/UNUSUAL_LOCATION/run",
                        null, 401, 200, 200, 403),

                // Admin endpoints (ROLE_ADMIN)
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/analytics/summary",
                        () -> "/api/v1/admin/analytics/summary", null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/analytics/risk-distribution",
                        () -> "/api/v1/admin/analytics/risk-distribution", null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/analytics/trend",
                        () -> "/api/v1/admin/analytics/trend", null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/transactions",
                        () -> "/api/v1/admin/transactions", null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/transactions/{transactionId}",
                        () -> "/api/v1/admin/transactions/" + txAId, null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/alerts",
                        () -> "/api/v1/admin/alerts", null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/alerts/{alertId}",
                        () -> "/api/v1/admin/alerts/" + alertA.getId(), null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.POST, "/api/v1/admin/alerts/{alertId}/notes",
                        () -> "/api/v1/admin/alerts/" + alertA.getId() + "/notes",
                        () -> """
                                { "note": "Matrix authorization note." }
                                """,
                        401, 403, 403, 201),
                new MatrixRow(HttpMethod.POST, "/api/v1/admin/alerts/{alertId}/status",
                        () -> "/api/v1/admin/alerts/" + openAlertA.getId() + "/status",
                        () -> """
                                { "status": "CONFIRMED_FRAUD", "findings": "Confirmed during matrix verification." }
                                """,
                        401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/fraud-cases",
                        () -> "/api/v1/admin/fraud-cases", null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/fraud-cases/{caseId}",
                        () -> "/api/v1/admin/fraud-cases/" + caseAId, null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/customers",
                        () -> "/api/v1/admin/customers", null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/customers/{customerId}",
                        () -> "/api/v1/admin/customers/" + customerA.customerId(), null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/customers/{customerId}/transactions",
                        () -> "/api/v1/admin/customers/" + customerA.customerId() + "/transactions",
                        null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.PATCH, "/api/v1/admin/customers/{customerId}/status",
                        () -> "/api/v1/admin/customers/" + customerB.customerId() + "/status",
                        () -> """
                                { "enabled": true }
                                """,
                        401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/rules",
                        () -> "/api/v1/admin/rules", null, 401, 403, 403, 200),
                new MatrixRow(HttpMethod.PUT, "/api/v1/admin/rules/{ruleCode}",
                        () -> "/api/v1/admin/rules/UNUSUAL_LOCATION",
                        () -> """
                                { "enabled": true, "weight": 15, "params": { "lookbackDays": 180 }, "version": 0 }
                                """,
                        401, 403, 403, 200),
                new MatrixRow(HttpMethod.PUT, "/api/v1/admin/classification-thresholds",
                        () -> "/api/v1/admin/classification-thresholds",
                        () -> """
                                { "suspiciousMin": 30, "highRiskMin": 60, "version": 0 }
                                """,
                        401, 403, 403, 200),
                new MatrixRow(HttpMethod.GET, "/api/v1/admin/audit-logs",
                        () -> "/api/v1/admin/audit-logs", null, 401, 403, 403, 200)
        );

        // 1. Completeness check: every /api/v1/** endpoint registered in Spring MVC must be in the matrix
        Set<EndpointKey> registeredEndpoints = new HashSet<>();
        for (RequestMappingInfo info : handlerMapping.getHandlerMethods().keySet()) {
            Set<String> patterns = info.getPatternValues();
            Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
            for (String pattern : patterns) {
                if (pattern.startsWith("/api/v1/")) {
                    for (RequestMethod m : methods) {
                        registeredEndpoints.add(new EndpointKey(HttpMethod.valueOf(m.name()), pattern));
                    }
                }
            }
        }
        Set<EndpointKey> matrixKeys = new HashSet<>();
        for (MatrixRow row : matrix) {
            matrixKeys.add(row.key());
        }
        assertThat(matrixKeys)
                .as("Authorization matrix must cover every /api/v1/** endpoint")
                .containsExactlyInAnyOrderElementsOf(registeredEndpoints);

        // 2. Execute every row against anonymous, customer A, customer B, and admin
        for (MatrixRow row : matrix) {
            assertCall(row.method(), row.resolvedPath().get(), null, row.bodySupplier(), row.anonStatus());
            assertCall(row.method(), row.resolvedPath().get(), headerA, row.bodySupplier(), row.custAStatus());
            assertCall(row.method(), row.resolvedPath().get(), headerB, row.bodySupplier(), row.custBStatus());
            assertCall(row.method(), row.resolvedPath().get(), adminHeader, row.bodySupplier(), row.adminStatus());
        }
    }

    private void assertCall(
            HttpMethod method,
            String path,
            String authHeader,
            Supplier<String> bodySupplier,
            int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, path);
        if (authHeader != null) {
            builder.header("Authorization", authHeader);
        }
        if (bodySupplier != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(bodySupplier.get());
        }
        mockMvc.perform(builder)
                .andExpect(status().is(expectedStatus));
    }
}
