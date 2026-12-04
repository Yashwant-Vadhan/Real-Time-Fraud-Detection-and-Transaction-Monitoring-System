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

class FraudCasesIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;
    @Autowired
    private AlertService alertService;

    @Test
    void caseLifecycleListFiltersAndDetailWorkEndToEnd() throws Exception {
        UUID adminId = testData.insertUser(testData.user()
                .admin()
                .name("Case Decider")
                .email("decider.cases@example.test")
                .build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Neha Verma")
                .email("neha.cases@example.test")
                .registeredLocation("Bengaluru")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        FraudAlert alert = createAlert(customer.customerId());

        // Add investigation note
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "note": "Reviewed merchant velocity and IP trace." }
                                """))
                .andExpect(status().isCreated());

        // First final decision -> creates FraudCase
        MvcResult firstDecision = mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CONFIRMED_FRAUD", "findings": "Confirmed unauthorized card use." }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode firstCase = OBJECT_MAPPER.readTree(firstDecision.getResponse().getContentAsString()).get("case");
        String caseId = firstCase.get("id").asString();
        long caseNumber = firstCase.get("caseNumber").asLong();
        assertThat(caseNumber).isPositive();

        // Reopen -> retains previous findings while status = UNDER_INVESTIGATION
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "UNDER_INVESTIGATION", "reason": "Customer called to verify." }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.case.id").value(caseId))
                .andExpect(jsonPath("$.case.status").value("UNDER_INVESTIGATION"))
                .andExpect(jsonPath("$.case.finalFindings").value("Confirmed unauthorized card use."));

        // Second final decision -> mirrors onto the same FraudCase
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "FALSE_POSITIVE", "findings": "Customer verified purchase via OTP." }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.case.id").value(caseId))
                .andExpect(jsonPath("$.case.caseNumber").value(caseNumber))
                .andExpect(jsonPath("$.case.status").value("FALSE_POSITIVE"));

        // D10 list with status & date filters
        mockMvc.perform(get("/api/v1/admin/fraud-cases")
                        .param("status", "FALSE_POSITIVE")
                        .param("from", clock.instant().minusSeconds(60).toString())
                        .param("to", clock.instant().plusSeconds(60).toString())
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(caseId))
                .andExpect(jsonPath("$.content[0].caseNumber").value(caseNumber))
                .andExpect(jsonPath("$.content[0].customerName").value("Neha Verma"))
                .andExpect(jsonPath("$.content[0].decidedBy.name").value("Case Decider"));

        mockMvc.perform(get("/api/v1/admin/fraud-cases")
                        .param("status", "CONFIRMED_FRAUD")
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == '" + caseId + "')]").isEmpty());

        // D11 detail
        mockMvc.perform(get("/api/v1/admin/fraud-cases/{caseId}", caseId)
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.case.id").value(caseId))
                .andExpect(jsonPath("$.case.finalFindings").value("Customer verified purchase via OTP."))
                .andExpect(jsonPath("$.alert.id").value(alert.getId().toString()))
                .andExpect(jsonPath("$.transaction.id").value(alert.getTransactionId().toString()))
                .andExpect(jsonPath("$.notes", hasSize(1)))
                .andExpect(jsonPath("$.statusHistory", hasSize(4)));

        // Customer gets 403; unknown case gets 404
        mockMvc.perform(get("/api/v1/admin/fraud-cases")
                        .header("Authorization", customerHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/fraud-cases/{caseId}", UUID.randomUUID())
                        .header("Authorization", adminHeader))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private FraudAlert createAlert(UUID customerId) {
        Instant now = clock.instant();
        UUID txId = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txId,
                customerId,
                new BigDecimal("42000.00"),
                "City Electronics",
                TransactionType.CARD,
                "Mumbai",
                now,
                TransactionStatus.FLAGGED,
                50,
                com.frauddetection.transaction.domain.RiskClassification.SUSPICIOUS,
                TransactionSource.MANUAL,
                now));
        RiskAssessment assessment = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(),
                txId,
                (short) 50,
                50,
                RiskClassification.SUSPICIOUS,
                List.of(),
                "Flagged",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        return alertService.createFor(
                txId, customerId, assessment.getId(), (short) 50, RiskClassification.SUSPICIOUS);
    }
}
