package com.frauddetection.investigation;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.investigation.repository.InvestigationNoteRepository;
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
import org.springframework.web.HttpRequestMethodNotSupportedException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InvestigationNotesIT extends AbstractIntegrationTest {

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;

    @Autowired
    private AlertService alertService;

    @Autowired
    private InvestigationNoteRepository noteRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void adminCanAppendNotesValidatesLengthAuditsAndBlocksCustomerOrEdit() throws Exception {
        UUID adminId = testData.insertUser(testData.user()
                .admin()
                .name("Analyst Priya")
                .email("priya.notes@example.test")
                .build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("cust.notes@example.test")
                .registeredLocation("Chennai")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        FraudAlert alert = createAlert(customer.customerId());

        // Customer token -> 403
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "note": "Customer attempt" }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Empty note -> 400
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "note": "   " }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Over-length note (2001 chars) -> 400
        String tooLongJson = String.format("{\"note\":\"%s\"}", "x".repeat(2001));
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tooLongJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Valid note -> 201
        mockMvc.perform(post("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "note": "Called cardholder; awaiting callback." }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.id").value(adminId.toString()))
                .andExpect(jsonPath("$.author.name").value("Analyst Priya"))
                .andExpect(jsonPath("$.note").value("Called cardholder; awaiting callback."))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        assertThat(noteRepository.findByAlertIdOrderByCreatedAtAsc(alert.getId())).hasSize(1);
        assertThat(auditLogRepository.findAll())
                .anyMatch(log -> log.getAction() == AuditAction.ALERT_NOTE_ADDED
                        && log.getEntityId().equals(alert.getId().toString()));

        // No edit or delete path exists
        mockMvc.perform(put("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", adminHeader))
                .andExpect(result -> assertThat(result.getResolvedException())
                        .isInstanceOf(HttpRequestMethodNotSupportedException.class));
        mockMvc.perform(delete("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", adminHeader))
                .andExpect(result -> assertThat(result.getResolvedException())
                        .isInstanceOf(HttpRequestMethodNotSupportedException.class));
    }

    private FraudAlert createAlert(UUID customerId) {
        Instant now = clock.instant();
        UUID txId = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txId,
                customerId,
                new BigDecimal("40000.00"),
                "Jewel Mart",
                TransactionType.CARD,
                "Delhi",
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
