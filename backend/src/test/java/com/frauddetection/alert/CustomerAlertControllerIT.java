package com.frauddetection.alert;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.investigation.service.InvestigationNoteService;
import com.frauddetection.investigation.service.InvestigationService;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.TriggeredRuleSnapshot;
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
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerAlertControllerIT extends AbstractIntegrationTest {

    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;
    @Autowired
    private AlertService alertService;
    @Autowired
    private InvestigationNoteService noteService;
    @Autowired
    private InvestigationService investigationService;

    @Test
    void listsFiltersPaginatesEnforcesOwnershipAndStripsInternalInvestigationData() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().email("adm.calert@example.test").build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customerA = testData.insertCustomer(testData.user()
                .email("a.calert@example.test")
                .registeredLocation("Chennai")
                .build());
        TestDataBuilders.TestCustomer customerB = testData.insertCustomer(testData.user()
                .email("b.calert@example.test")
                .registeredLocation("Mumbai")
                .build());
        String headerA = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerA.userId()));
        String headerB = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerB.userId()));

        FraudAlert alertOpen = createAlert(customerA.customerId(), (short) 45, RiskClassification.SUSPICIOUS, TransactionStatus.FLAGGED);
        FraudAlert alertClosed = createAlert(customerA.customerId(), (short) 80, RiskClassification.HIGH_RISK, TransactionStatus.BLOCKED);

        // Admin adds internal note + findings + case on alertClosed
        noteService.addNote(alertClosed.getId(), adminId, "SECRET_INTERNAL_NOTE");
        investigationService.changeStatus(
                alertClosed.getId(), adminId, InvestigationStatus.CONFIRMED_FRAUD,
                "SECRET_INTERNAL_FINDINGS_TEXT", null);

        // Auth checks
        mockMvc.perform(get("/api/v1/customer/alerts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/customer/alerts").header("Authorization", adminHeader))
                .andExpect(status().isForbidden());

        // C6 list with investigationStatus filter & pagination
        mockMvc.perform(get("/api/v1/customer/alerts")
                        .param("investigationStatus", "UNDER_INVESTIGATION")
                        .param("page", "0")
                        .param("size", "10")
                        .header("Authorization", headerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(alertOpen.getId().toString()))
                .andExpect(jsonPath("$.content[0].transaction.merchantName").value("Jewel Mart"));

        // C7 detail: customer-safe assessment, no notes/findings/history/case/config/rawScore
        MvcResult detailRes = mockMvc.perform(get("/api/v1/customer/alerts/{id}", alertClosed.getId())
                        .header("Authorization", headerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(alertClosed.getId().toString()))
                .andExpect(jsonPath("$.riskScore").value(80))
                .andExpect(jsonPath("$.riskAssessment.riskScore").value(80))
                .andExpect(jsonPath("$.riskAssessment.rawScore").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.configSnapshot").doesNotExist())
                .andExpect(jsonPath("$.notes").doesNotExist())
                .andExpect(jsonPath("$.statusHistory").doesNotExist())
                .andExpect(jsonPath("$.case").doesNotExist())
                .andReturn();

        String body = detailRes.getResponse().getContentAsString();
        assertThat(body).doesNotContain("SECRET_INTERNAL_NOTE", "SECRET_INTERNAL_FINDINGS_TEXT");

        // Foreign alert -> 404 NOT_FOUND
        mockMvc.perform(get("/api/v1/customer/alerts/{id}", alertClosed.getId())
                        .header("Authorization", headerB))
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
                new BigDecimal("55000.00"),
                "Jewel Mart",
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
                List.of(new TriggeredRuleSnapshot(
                        "HIGH_VALUE", "High-value transaction", score, score,
                        "Internal rule reason", "This payment amount is unusually high.",
                        null)),
                "Customer-safe summary",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        return alertService.createFor(txId, customerId, assessment.getId(), score, classification);
    }
}
