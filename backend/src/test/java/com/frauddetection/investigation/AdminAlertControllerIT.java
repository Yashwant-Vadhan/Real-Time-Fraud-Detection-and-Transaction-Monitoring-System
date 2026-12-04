package com.frauddetection.investigation;

import com.frauddetection.alert.domain.FraudAlert;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminAlertControllerIT extends AbstractIntegrationTest {

    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;
    @Autowired
    private AlertService alertService;

    @Test
    void listFiltersSortWhitelistAndDetailD7WorkAndRejectCustomer() throws Exception {
        UUID adminId = testData.insertUser(testData.user()
                .admin()
                .name("Alert Admin")
                .email("admin.alerts@example.test")
                .build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customerA = testData.insertCustomer(testData.user()
                .name("Vikram S")
                .email("vikram.alerts@example.test")
                .registeredLocation("Chennai")
                .build());
        TestDataBuilders.TestCustomer customerB = testData.insertCustomer(testData.user()
                .name("Divya M")
                .email("divya.alerts@example.test")
                .registeredLocation("Mumbai")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerA.userId()));

        FraudAlert alertA = createAlert(customerA.customerId(), (short) 45, RiskClassification.SUSPICIOUS, TransactionStatus.FLAGGED);
        FraudAlert alertB = createAlert(customerB.customerId(), (short) 85, RiskClassification.HIGH_RISK, TransactionStatus.BLOCKED);

        // Add note & confirm fraud on alertB so D7 detail has notes, history, and case
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/notes", alertB.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "note": "Verified high-risk anomaly." }
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alertB.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CONFIRMED_FRAUD", "findings": "Confirmed unauthorized overseas purchase." }
                                """))
                .andExpect(status().isOk());

        // Customer gets 403
        mockMvc.perform(get("/api/v1/admin/alerts")
                        .header("Authorization", customerHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/alerts/{id}", alertA.getId())
                        .header("Authorization", customerHeader))
                .andExpect(status().isForbidden());

        // D6 filters & sort whitelist
        mockMvc.perform(get("/api/v1/admin/alerts")
                        .param("investigationStatus", "CONFIRMED_FRAUD")
                        .param("riskClassification", "HIGH_RISK")
                        .param("customerId", customerB.customerId().toString())
                        .param("from", clock.instant().minusSeconds(60).toString())
                        .param("to", clock.instant().plusSeconds(60).toString())
                        .param("sort", "riskScore,desc")
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(alertB.getId().toString()))
                .andExpect(jsonPath("$.content[0].customerName").value("Divya M"))
                .andExpect(jsonPath("$.content[0].riskScore").value(85));

        // Unsupported sort field -> 400
        mockMvc.perform(get("/api/v1/admin/alerts")
                        .param("sort", "amount,desc")
                        .header("Authorization", adminHeader))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // D7 detail contains every required field
        mockMvc.perform(get("/api/v1/admin/alerts/{id}", alertB.getId())
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alert.id").value(alertB.getId().toString()))
                .andExpect(jsonPath("$.alert.customerName").value("Divya M"))
                .andExpect(jsonPath("$.transaction.id").value(alertB.getTransactionId().toString()))
                .andExpect(jsonPath("$.transaction.riskAssessment.riskScore").value(85))
                .andExpect(jsonPath("$.customer.id").value(customerB.customerId().toString()))
                .andExpect(jsonPath("$.customer.email").value("divya.alerts@example.test"))
                .andExpect(jsonPath("$.customer.registeredLocation").value("Mumbai"))
                .andExpect(jsonPath("$.customer.totalTransactions").value(1))
                .andExpect(jsonPath("$.notes", hasSize(1)))
                .andExpect(jsonPath("$.statusHistory", hasSize(2)))
                .andExpect(jsonPath("$.case.status").value("CONFIRMED_FRAUD"))
                .andExpect(jsonPath("$.case.caseNumber").isNumber());

        // Missing alert -> 404
        mockMvc.perform(get("/api/v1/admin/alerts/{id}", UUID.randomUUID())
                        .header("Authorization", adminHeader))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private FraudAlert createAlert(
            UUID customerId,
            short score,
            RiskClassification classification,
            TransactionStatus status) {
        Instant now = clock.instant();
        UUID txId = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txId,
                customerId,
                new BigDecimal("48000.00"),
                "Global Store",
                TransactionType.CARD,
                "Delhi",
                now,
                status,
                (int) score,
                com.frauddetection.transaction.domain.RiskClassification.valueOf(classification.name()),
                TransactionSource.MANUAL,
                now));
        RiskAssessment assessment = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(),
                txId,
                score,
                score,
                classification,
                List.of(),
                "Admin alert assessment",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        return alertService.createFor(txId, customerId, assessment.getId(), score, classification);
    }
}
