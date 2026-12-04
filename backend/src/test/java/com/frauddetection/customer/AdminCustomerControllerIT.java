package com.frauddetection.customer;

import com.frauddetection.alert.service.AlertService;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for D12, D13, and D14 admin customer endpoints (T4-011).
 */
class AdminCustomerControllerIT extends AbstractIntegrationTest {

    @Autowired
    private AlertService alertService;
    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;

    @Test
    void listDetailAndTransactionsWorkWithBatchCountsAndStatistics() throws Exception {
        UUID adminId = testData.insertUser(testData.user()
                .admin()
                .name("Customer Admin")
                .email("admin.customers@example.test")
                .build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer asha = testData.insertCustomer(testData.user()
                .name("Asha Raman")
                .email("asha.cust@example.test")
                .registeredLocation("Bengaluru")
                .enabled(true)
                .build());
        TestDataBuilders.TestCustomer ravi = testData.insertCustomer(testData.user()
                .name("Ravi Kumar")
                .email("ravi.cust@example.test")
                .registeredLocation("Chennai")
                .enabled(false)
                .build());

        Instant t1 = clock.instant();
        Instant t2 = t1.plusSeconds(60);
        Instant t3 = t2.plusSeconds(60);

        // 3 transactions for Asha: 1 NORMAL/APPROVED, 1 SUSPICIOUS/FLAGGED, 1 HIGH_RISK/BLOCKED
        testData.insertTransaction(testData.transaction(asha.customerId())
                .amount("1200.50")
                .merchantName("Book Store")
                .transactionType("UPI")
                .location("Bengaluru")
                .status("APPROVED")
                .riskScore(5)
                .riskClassification("NORMAL")
                .timestamp(t1)
                .build());
        UUID flaggedTx = testData.insertTransaction(testData.transaction(asha.customerId())
                .amount("18000.00")
                .merchantName("Electronics Hub")
                .transactionType("CARD")
                .location("Mumbai")
                .status("FLAGGED")
                .riskScore(42)
                .riskClassification("SUSPICIOUS")
                .timestamp(t2)
                .build());
        UUID blockedTx = testData.insertTransaction(testData.transaction(asha.customerId())
                .amount("75000.00")
                .merchantName("Jewel Palace")
                .transactionType("CARD")
                .location("Dubai")
                .status("BLOCKED")
                .riskScore(80)
                .riskClassification("HIGH_RISK")
                .timestamp(t3)
                .build());

        createAlertForTransaction(flaggedTx, asha.customerId(), (short) 42, RiskClassification.SUSPICIOUS, t2);
        createAlertForTransaction(blockedTx, asha.customerId(), (short) 80, RiskClassification.HIGH_RISK, t3);

        // D12: list all customers
        mockMvc.perform(get("/api/v1/admin/customers")
                        .header("Authorization", adminHeader)
                        .param("sort", "registeredLocation,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(asha.customerId().toString()))
                .andExpect(jsonPath("$.content[0].name").value("Asha Raman"))
                .andExpect(jsonPath("$.content[0].transactionCount").value(3))
                .andExpect(jsonPath("$.content[0].alertCount").value(2))
                .andExpect(jsonPath("$.content[1].id").value(ravi.customerId().toString()))
                .andExpect(jsonPath("$.content[1].enabled").value(false))
                .andExpect(jsonPath("$.content[1].transactionCount").value(0))
                .andExpect(jsonPath("$.content[1].alertCount").value(0));

        // D12: filter by q and enabled
        mockMvc.perform(get("/api/v1/admin/customers")
                        .header("Authorization", adminHeader)
                        .param("q", "ravi.cust")
                        .param("enabled", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(ravi.customerId().toString()));

        // D13: customer detail with statistics
        mockMvc.perform(get("/api/v1/admin/customers/{customerId}", asha.customerId())
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(asha.customerId().toString()))
                .andExpect(jsonPath("$.name").value("Asha Raman"))
                .andExpect(jsonPath("$.transactionCount").value(3))
                .andExpect(jsonPath("$.alertCount").value(2))
                .andExpect(jsonPath("$.stats.byClassification.normal").value(1))
                .andExpect(jsonPath("$.stats.byClassification.suspicious").value(1))
                .andExpect(jsonPath("$.stats.byClassification.highRisk").value(1))
                .andExpect(jsonPath("$.stats.byStatus.approved").value(1))
                .andExpect(jsonPath("$.stats.byStatus.flagged").value(1))
                .andExpect(jsonPath("$.stats.byStatus.blocked").value(1))
                .andExpect(jsonPath("$.stats.totalApprovedAmount").value(1200.5));

        // D14: customer transactions with C3 filters
        mockMvc.perform(get("/api/v1/admin/customers/{customerId}/transactions", asha.customerId())
                        .header("Authorization", adminHeader)
                        .param("status", "BLOCKED")
                        .param("sort", "amount,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(blockedTx.toString()));

        // 404 for unknown customer
        mockMvc.perform(get("/api/v1/admin/customers/{customerId}", UUID.randomUUID())
                        .header("Authorization", adminHeader))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void rejectsCustomerTokenWith403AndAnonymousWith401() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Regular Customer")
                .email("regular.cust@example.test")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        mockMvc.perform(get("/api/v1/admin/customers")
                        .header("Authorization", customerHeader))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/admin/customers/{customerId}", customer.customerId())
                        .header("Authorization", customerHeader))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/admin/customers/{customerId}/transactions", customer.customerId())
                        .header("Authorization", customerHeader))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/admin/customers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private void createAlertForTransaction(
            UUID txId,
            UUID customerId,
            short score,
            RiskClassification classification,
            Instant now) {
        RiskAssessment assessment = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(),
                txId,
                score,
                score,
                classification,
                List.of(),
                "Test assessment",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        alertService.createFor(txId, customerId, assessment.getId(), score, classification);
    }
}
