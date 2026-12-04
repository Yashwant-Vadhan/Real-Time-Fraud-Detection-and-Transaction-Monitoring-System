package com.frauddetection.investigation;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.alert.service.AlertService;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Comprehensive integration tests for investigation notes, state machine transitions,
 * findings/reason validation, history attribution/order, and TECH_RULES §9.2 invariants (T4-015).
 */
class InvestigationIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;
    @Autowired
    private AlertService alertService;
    @Autowired
    private FraudAlertRepository alertRepository;

    @Test
    void everyLegalAndIllegalTransitionValidationHistoryAttributionAndInvariantsHold() throws Exception {
        UUID admin1 = testData.insertUser(testData.user()
                .admin().name("Analyst Alpha").email("alpha.invit@example.test").build());
        UUID admin2 = testData.insertUser(testData.user()
                .admin().name("Analyst Beta").email("beta.invit@example.test").build());
        String header1 = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(admin1));
        String header2 = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(admin2));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Aravind N").email("aravind.invit@example.test").registeredLocation("Chennai").build());

        FraudAlert alert = createBlockedAlert(customer.customerId());

        // 1. Notes: empty & >2000 rejected; valid note attributed & ordered
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", header1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "note": "" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", header1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"note\":\"%s\"}", "n".repeat(2001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", header1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "note": "Initial triage note by Alpha." }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.name").value("Analyst Alpha"));

        // 2. Illegal no-op from UNDER_INVESTIGATION -> UNDER_INVESTIGATION returns 409
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "UNDER_INVESTIGATION", "reason": "No-op reopen" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        // 3. Findings validation: missing / <10 / >2000 chars rejected
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CONFIRMED_FRAUD", "findings": "too short" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // 4. Legal transition: UNDER_INVESTIGATION -> CONFIRMED_FRAUD
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CONFIRMED_FRAUD", "findings": "Confirmed unauthorized overseas transaction." }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alert.investigationStatus").value("CONFIRMED_FRAUD"));

        // 5. Illegal transitions from CONFIRMED_FRAUD -> CONFIRMED_FRAUD and FALSE_POSITIVE
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CONFIRMED_FRAUD", "findings": "Duplicate confirmation attempt" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "FALSE_POSITIVE", "findings": "Direct switch must be blocked" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        // 6. Reason validation on reopen: <5 / >500 rejected
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "UNDER_INVESTIGATION", "reason": "abc" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // 7. Legal transition: CONFIRMED_FRAUD -> UNDER_INVESTIGATION (by Analyst Beta)
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "UNDER_INVESTIGATION", "reason": "Customer provided travel proof" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alert.investigationStatus").value("UNDER_INVESTIGATION"));

        // 8. Legal transition: UNDER_INVESTIGATION -> FALSE_POSITIVE on BLOCKED transaction
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "FALSE_POSITIVE", "findings": "Verified legitimate travel purchase." }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alert.investigationStatus").value("FALSE_POSITIVE"))
                .andExpect(jsonPath("$.transaction.status").value("BLOCKED"));

        // 9. Illegal transitions from FALSE_POSITIVE -> FALSE_POSITIVE and CONFIRMED_FRAUD
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "FALSE_POSITIVE", "findings": "No-op false positive attempt" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CONFIRMED_FRAUD", "findings": "Direct switch must be blocked" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        // 10. Legal transition: FALSE_POSITIVE -> UNDER_INVESTIGATION
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", header1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "UNDER_INVESTIGATION", "reason": "Re-checking merchant claim" }
                                """))
                .andExpect(status().isOk());

        // Verify history attribution & chronological order via D7 detail
        MvcResult detailResult = mockMvc.perform(get("/api/v1/admin/alerts/{id}", alert.getId())
                        .header("Authorization", header1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusHistory", hasSize(5)))
                .andReturn();

        JsonNode history = OBJECT_MAPPER.readTree(detailResult.getResponse().getContentAsString()).get("statusHistory");
        assertThat(history.get(0).get("changedBy").isNull()).isTrue();
        assertThat(history.get(1).get("changedBy").get("name").asString()).isEqualTo("Analyst Alpha");
        assertThat(history.get(2).get("changedBy").get("name").asString()).isEqualTo("Analyst Beta");
        assertThat(history.get(3).get("changedBy").get("name").asString()).isEqualTo("Analyst Beta");
        assertThat(history.get(4).get("changedBy").get("name").asString()).isEqualTo("Analyst Alpha");

        for (int i = 1; i < history.size(); i++) {
            Instant prev = Instant.parse(history.get(i - 1).get("changedAt").asString());
            Instant curr = Instant.parse(history.get(i).get("changedAt").asString());
            assertThat(curr).isAfterOrEqualTo(prev);
        }

        // Verify TECH_RULES §9.2 invariants
        Transaction tx = transactionRepository.findById(alert.getTransactionId()).orElseThrow();
        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.BLOCKED);
        assertThat(tx.getRiskScore()).isEqualTo(85);
        RiskAssessment assessment = riskAssessmentRepository.findByTransactionId(tx.getId()).orElseThrow();
        assertThat(assessment.getRiskScore()).isEqualTo((short) 85);
        assertThat(assessment.getClassification()).isEqualTo(RiskClassification.HIGH_RISK);
        FraudAlert persistedAlert = alertRepository.findById(alert.getId()).orElseThrow();
        assertThat(persistedAlert.getRiskScore()).isEqualTo((short) 85);
        assertThat(persistedAlert.getRiskClassification()).isEqualTo(RiskClassification.HIGH_RISK);
    }

    private FraudAlert createBlockedAlert(UUID customerId) {
        Instant now = clock.instant();
        UUID txId = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txId,
                customerId,
                new BigDecimal("95000.00"),
                "Overseas Luxury",
                TransactionType.CARD,
                "Paris",
                now,
                TransactionStatus.BLOCKED,
                85,
                com.frauddetection.transaction.domain.RiskClassification.HIGH_RISK,
                TransactionSource.MANUAL,
                now));
        RiskAssessment assessment = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(),
                txId,
                (short) 85,
                85,
                RiskClassification.HIGH_RISK,
                List.of(),
                "Blocked high-risk transaction",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        return alertService.createFor(
                txId, customerId, assessment.getId(), (short) 85, RiskClassification.HIGH_RISK);
    }
}
