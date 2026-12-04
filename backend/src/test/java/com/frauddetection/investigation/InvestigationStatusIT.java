package com.frauddetection.investigation;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.repository.AuditLogRepository;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InvestigationStatusIT extends AbstractIntegrationTest {

    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;
    @Autowired
    private AlertService alertService;
    @Autowired
    private FraudAlertRepository alertRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void transitionsWorkEnforceConflictsAndLeaveAssessmentTransactionAndAlertScoreUnchanged() throws Exception {
        UUID adminId = testData.insertUser(testData.user()
                .admin()
                .name("Lead Analyst")
                .email("lead.status@example.test")
                .build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Rohan K")
                .email("rohan.status@example.test")
                .registeredLocation("Chennai")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        FraudAlert alert = createBlockedAlert(customer.customerId());

        // Customer gets 403
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CONFIRMED_FRAUD", "findings": "Customer cannot decide" }
                                """))
                .andExpect(status().isForbidden());

        // Transition 1: UNDER_INVESTIGATION -> CONFIRMED_FRAUD
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CONFIRMED_FRAUD", "findings": "Verified unauthorized overseas card usage." }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alert.investigationStatus").value("CONFIRMED_FRAUD"))
                .andExpect(jsonPath("$.case.status").value("CONFIRMED_FRAUD"))
                .andExpect(jsonPath("$.case.caseNumber").isNumber())
                .andExpect(jsonPath("$.statusHistory", hasSize(2)));

        // Illegal transition: CONFIRMED_FRAUD -> FALSE_POSITIVE returns 409 INVALID_STATUS_TRANSITION
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "FALSE_POSITIVE", "findings": "Should be rejected with 409" }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        // Transition 2: Reopen CONFIRMED_FRAUD -> UNDER_INVESTIGATION
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "UNDER_INVESTIGATION", "reason": "Customer disputed findings" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alert.investigationStatus").value("UNDER_INVESTIGATION"))
                .andExpect(jsonPath("$.case.status").value("UNDER_INVESTIGATION"))
                .andExpect(jsonPath("$.case.finalFindings").value("Verified unauthorized overseas card usage."))
                .andExpect(jsonPath("$.statusHistory", hasSize(3)));

        // Transition 3: UNDER_INVESTIGATION -> FALSE_POSITIVE (blocked transaction remains BLOCKED!)
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "FALSE_POSITIVE", "findings": "Customer verified travel and purchase." }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alert.investigationStatus").value("FALSE_POSITIVE"))
                .andExpect(jsonPath("$.case.status").value("FALSE_POSITIVE"))
                .andExpect(jsonPath("$.transaction.status").value("BLOCKED"))
                .andExpect(jsonPath("$.statusHistory", hasSize(4)));

        // Invariants: assessment, transaction status/score, and alert score/classification unchanged
        Transaction tx = transactionRepository.findById(alert.getTransactionId()).orElseThrow();
        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.BLOCKED);
        assertThat(tx.getRiskScore()).isEqualTo(75);

        RiskAssessment assessment = riskAssessmentRepository.findByTransactionId(tx.getId()).orElseThrow();
        assertThat(assessment.getRiskScore()).isEqualTo((short) 75);
        assertThat(assessment.getClassification()).isEqualTo(RiskClassification.HIGH_RISK);

        FraudAlert updatedAlert = alertRepository.findById(alert.getId()).orElseThrow();
        assertThat(updatedAlert.getRiskScore()).isEqualTo((short) 75);
        assertThat(updatedAlert.getRiskClassification()).isEqualTo(RiskClassification.HIGH_RISK);
        assertThat(updatedAlert.getInvestigationStatus()).isEqualTo(InvestigationStatus.FALSE_POSITIVE);

        assertThat(auditLogRepository.findAll())
                .filteredOn(log -> log.getAction() == AuditAction.ALERT_STATUS_CHANGED
                        && log.getEntityId().equals(alert.getId().toString()))
                .hasSize(3);
    }

    private FraudAlert createBlockedAlert(UUID customerId) {
        Instant now = clock.instant();
        UUID txId = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txId,
                customerId,
                new BigDecimal("85000.00"),
                "Luxury Goods",
                TransactionType.CARD,
                "London",
                now,
                TransactionStatus.BLOCKED,
                75,
                com.frauddetection.transaction.domain.RiskClassification.HIGH_RISK,
                TransactionSource.MANUAL,
                now));
        RiskAssessment assessment = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(),
                txId,
                (short) 75,
                75,
                RiskClassification.HIGH_RISK,
                List.of(),
                "Blocked",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        return alertService.createFor(
                txId, customerId, assessment.getId(), (short) 75, RiskClassification.HIGH_RISK);
    }
}
