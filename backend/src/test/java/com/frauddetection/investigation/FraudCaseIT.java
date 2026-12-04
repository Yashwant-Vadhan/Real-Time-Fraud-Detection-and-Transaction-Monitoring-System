package com.frauddetection.investigation;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.investigation.repository.FraudCaseRepository;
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
 * Integration tests for fraud case creation, mirroring across reopen/re-decide cycles,
 * D10 list filtering, and D11 detail (T4-015).
 */
class FraudCaseIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;
    @Autowired
    private AlertService alertService;
    @Autowired
    private FraudCaseRepository fraudCaseRepository;

    @Test
    void caseIsCreatedOnceMirroredOnReDecisionsAndQueryableViaD10AndD11() throws Exception {
        UUID adminId = testData.insertUser(testData.user()
                .admin().name("Case Supervisor").email("sup.fcit@example.test").build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Sanya Kapoor").email("sanya.fcit@example.test").registeredLocation("Delhi").build());

        FraudAlert alert = createFlaggedAlert(customer.customerId());

        // Before any final decision, no fraud case exists
        assertThat(fraudCaseRepository.findByAlertId(alert.getId())).isEmpty();

        // First final decision creates exactly one FraudCase
        MvcResult res1 = mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "FALSE_POSITIVE", "findings": "Customer confirmed legitimate merchant charge." }
                                """))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode caseNode1 = OBJECT_MAPPER.readTree(res1.getResponse().getContentAsString()).get("case");
        UUID caseId = UUID.fromString(caseNode1.get("id").asString());
        long caseNumber = caseNode1.get("caseNumber").asLong();
        assertThat(caseNumber).isPositive();

        // Reopen retains previous findings while status becomes UNDER_INVESTIGATION
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "UNDER_INVESTIGATION", "reason": "Chargeback dispute received" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.case.id").value(caseId.toString()))
                .andExpect(jsonPath("$.case.status").value("UNDER_INVESTIGATION"))
                .andExpect(jsonPath("$.case.finalFindings").value("Customer confirmed legitimate merchant charge."));

        // Second final decision mirrors onto the SAME case row
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CONFIRMED_FRAUD", "findings": "Chargeback confirmed unauthorized usage." }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.case.id").value(caseId.toString()))
                .andExpect(jsonPath("$.case.caseNumber").value(caseNumber))
                .andExpect(jsonPath("$.case.status").value("CONFIRMED_FRAUD"))
                .andExpect(jsonPath("$.case.finalFindings").value("Chargeback confirmed unauthorized usage."));

        // D10 list filter by status & date range
        mockMvc.perform(get("/api/v1/admin/fraud-cases")
                        .param("status", "CONFIRMED_FRAUD")
                        .param("from", clock.instant().minusSeconds(60).toString())
                        .param("to", clock.instant().plusSeconds(60).toString())
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == '" + caseId + "')]").isNotEmpty());

        // D11 detail
        mockMvc.perform(get("/api/v1/admin/fraud-cases/{caseId}", caseId)
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.case.id").value(caseId.toString()))
                .andExpect(jsonPath("$.alert.id").value(alert.getId().toString()))
                .andExpect(jsonPath("$.transaction.id").value(alert.getTransactionId().toString()))
                .andExpect(jsonPath("$.statusHistory", hasSize(4)));
    }

    private FraudAlert createFlaggedAlert(UUID customerId) {
        Instant now = clock.instant();
        UUID txId = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txId,
                customerId,
                new BigDecimal("38000.00"),
                "Metro Electronics",
                TransactionType.CARD,
                "Mumbai",
                now,
                TransactionStatus.FLAGGED,
                45,
                com.frauddetection.transaction.domain.RiskClassification.SUSPICIOUS,
                TransactionSource.MANUAL,
                now));
        RiskAssessment assessment = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(),
                txId,
                (short) 45,
                45,
                RiskClassification.SUSPICIOUS,
                List.of(),
                "Flagged",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        return alertService.createFor(
                txId, customerId, assessment.getId(), (short) 45, RiskClassification.SUSPICIOUS);
    }
}
