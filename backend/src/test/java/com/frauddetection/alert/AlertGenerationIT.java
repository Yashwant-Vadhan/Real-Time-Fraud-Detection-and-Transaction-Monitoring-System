package com.frauddetection.alert;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.investigation.service.InvestigationNoteService;
import com.frauddetection.investigation.service.InvestigationService;
import com.frauddetection.notification.repository.NotificationRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration tests for alert generation (STANDARD, URGENT, none for NORMAL)
 * and customer visibility limits (T4-016).
 */
class AlertGenerationIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private FraudAlertRepository alertRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private InvestigationNoteService noteService;
    @Autowired
    private InvestigationService investigationService;

    @Test
    void alertNotificationAndAuditMatchClassificationAndCustomerViewsHideAdminData() throws Exception {
        UUID adminId = testData.insertUser(testData.user()
                .admin().email("admin.algen@example.test").build());
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("cust.algen@example.test")
                .registeredLocation("Chennai")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        long alertsBefore = alertRepository.count();
        long notifsBefore = notificationRepository.count();

        // 1. NORMAL -> no alert, no notification, no ALERT_CREATED
        MvcResult normalRes = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 500.00,
                                  "merchantName": "Daily Bakery",
                                  "transactionType": "UPI",
                                  "location": "Chennai"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.riskClassification").value("NORMAL"))
                .andExpect(jsonPath("$.alertId").doesNotExist())
                .andReturn();
        UUID normalTxId = UUID.fromString(OBJECT_MAPPER.readTree(normalRes.getResponse().getContentAsString()).get("id").asString());
        assertThat(alertRepository.findByTransactionId(normalTxId)).isEmpty();
        assertThat(alertRepository.count()).isEqualTo(alertsBefore);
        assertThat(notificationRepository.count()).isEqualTo(notifsBefore);

        // 2. SUSPICIOUS -> STANDARD alert, 1 notification, 1 ALERT_CREATED audit
        MvcResult susRes = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 30000.00,
                                  "merchantName": "Metro Electronics",
                                  "transactionType": "CARD",
                                  "location": "Mumbai"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.riskClassification").value("SUSPICIOUS"))
                .andExpect(jsonPath("$.alertId").isNotEmpty())
                .andReturn();
        JsonNode susJson = OBJECT_MAPPER.readTree(susRes.getResponse().getContentAsString());
        UUID susAlertId = UUID.fromString(susJson.get("alertId").asString());
        FraudAlert susAlert = alertRepository.findById(susAlertId).orElseThrow();
        assertThat(susAlert.getSeverity()).isEqualTo(AlertSeverity.STANDARD);

        // 3. HIGH_RISK -> URGENT alert, 1 notification, 1 ALERT_CREATED audit
        MvcResult highRes = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 60000.00,
                                  "merchantName": "Jewel Palace",
                                  "transactionType": "CARD",
                                  "location": "Delhi"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.riskClassification").value("HIGH_RISK"))
                .andExpect(jsonPath("$.alertId").isNotEmpty())
                .andReturn();
        JsonNode highJson = OBJECT_MAPPER.readTree(highRes.getResponse().getContentAsString());
        UUID highTxId = UUID.fromString(highJson.get("id").asString());
        UUID highAlertId = UUID.fromString(highJson.get("alertId").asString());
        FraudAlert highAlert = alertRepository.findById(highAlertId).orElseThrow();
        assertThat(highAlert.getSeverity()).isEqualTo(AlertSeverity.URGENT);

        assertThat(alertRepository.count()).isEqualTo(alertsBefore + 2);
        assertThat(notificationRepository.count()).isEqualTo(notifsBefore + 2);
        assertThat(auditLogRepository.findAll())
                .filteredOn(log -> log.getAction() == AuditAction.ALERT_CREATED
                        && (log.getEntityId().equals(susAlertId.toString())
                        || log.getEntityId().equals(highAlertId.toString())))
                .hasSize(2);

        // Admin investigates highAlert with internal note and findings
        noteService.addNote(highAlertId, adminId, "INTERNAL_CONFIDENTIAL_NOTE_42");
        investigationService.changeStatus(
                highAlertId, adminId, InvestigationStatus.CONFIRMED_FRAUD,
                "INTERNAL_CONFIDENTIAL_FINDINGS_99", null);

        // Customer endpoints must NEVER expose notes, findings, history, case, rawScore, or config
        MvcResult custAlertDetail = mockMvc.perform(get("/api/v1/customer/alerts/{id}", highAlertId)
                        .header("Authorization", customerHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes").doesNotExist())
                .andExpect(jsonPath("$.statusHistory").doesNotExist())
                .andExpect(jsonPath("$.case").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.rawScore").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.configSnapshot").doesNotExist())
                .andReturn();
        assertThat(custAlertDetail.getResponse().getContentAsString())
                .doesNotContain("INTERNAL_CONFIDENTIAL_NOTE_42", "INTERNAL_CONFIDENTIAL_FINDINGS_99");

        MvcResult custTxDetail = mockMvc.perform(get("/api/v1/customer/transactions/{id}", highTxId)
                        .header("Authorization", customerHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alertId").value(highAlertId.toString()))
                .andExpect(jsonPath("$.riskAssessment.rawScore").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.configSnapshot").doesNotExist())
                .andReturn();
        assertThat(custTxDetail.getResponse().getContentAsString())
                .doesNotContain("INTERNAL_CONFIDENTIAL_NOTE_42", "INTERNAL_CONFIDENTIAL_FINDINGS_99");
    }
}
