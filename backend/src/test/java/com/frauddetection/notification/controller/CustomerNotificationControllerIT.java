package com.frauddetection.notification.controller;

import com.frauddetection.notification.domain.Notification;
import com.frauddetection.notification.repository.NotificationRepository;
import com.frauddetection.notification.service.NotificationService;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerNotificationControllerIT extends AbstractIntegrationTest {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    void anonymousGets401AndAdminGets403() throws Exception {
        var adminId = testData.insertUser(
                testData.user().email("admin-ntf@fraud.local").role("ADMIN").build());

        mockMvc.perform(get("/api/v1/customer/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/customer/notifications")
                        .header("Authorization", "Bearer " + token(adminId, "ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void listsFiltersMarksReadAndIsolatesOtherCustomersWith404() throws Exception {
        var custA = testData.insertCustomer(testData.user().email("cust-a-ntf@example.com").build());
        var custB = testData.insertCustomer(testData.user().email("cust-b-ntf@example.com").build());

        Notification nA1 = createNotification(custA.customerId(), RiskClassification.SUSPICIOUS, "1500.00", "ShopA");
        Notification nA2 = createNotification(custA.customerId(), RiskClassification.HIGH_RISK, "85000.00", "ShopB");
        Notification nB1 = createNotification(custB.customerId(), RiskClassification.SUSPICIOUS, "2200.00", "ShopC");

        String tokenA = token(custA.userId(), "CUSTOMER");
        String tokenB = token(custB.userId(), "CUSTOMER");

        // C8: Customer A sees only A's 2 notifications
        mockMvc.perform(get("/api/v1/customer/notifications")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].read").value(false));

        // C9: Customer B cannot mark Customer A's notification read (404)
        mockMvc.perform(post("/api/v1/customer/notifications/{id}/read", nA1.getId())
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        // C9: Customer A marks nA1 read -> 204 and sets readAt
        mockMvc.perform(post("/api/v1/customer/notifications/{id}/read", nA1.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        Notification reloadedA1 = notificationRepository.findById(nA1.getId()).orElseThrow();
        assertThat(reloadedA1.isRead()).isTrue();
        assertThat(reloadedA1.getReadAt()).isNotNull();

        // C8 unreadOnly=true returns only nA2 for Customer A
        mockMvc.perform(get("/api/v1/customer/notifications")
                        .param("unreadOnly", "true")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(nA2.getId().toString()));

        // C10: Mark all read for Customer A -> 204, leaves Customer B's notification unread
        mockMvc.perform(post("/api/v1/customer/notifications/read-all")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/customer/notifications")
                        .param("unreadOnly", "true")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        Notification reloadedB1 = notificationRepository.findById(nB1.getId()).orElseThrow();
        assertThat(reloadedB1.isRead()).isFalse();
        assertThat(reloadedB1.getReadAt()).isNull();
    }

    private Notification createNotification(
            UUID customerId,
            RiskClassification classification,
            String amount,
            String merchant) {
        Instant ts = clock.instant();
        UUID txId = testData.insertTransaction(testData.transaction(customerId)
                .amount(new BigDecimal(amount))
                .merchantName(merchant)
                .status(classification == RiskClassification.HIGH_RISK ? "BLOCKED" : "FLAGGED")
                .riskScore(classification == RiskClassification.HIGH_RISK ? 80 : 40)
                .riskClassification(classification.name())
                .timestamp(ts)
                .build());

        UUID riskId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO risk_assessments (id, transaction_id, risk_score, raw_score, classification, triggered_rules, explanation, config_snapshot, assessed_at) "
                        + "VALUES (?, ?, ?, ?, ?, CAST('[]' AS jsonb), 'Test', CAST('{}' AS jsonb), ?)",
                riskId,
                txId,
                classification == RiskClassification.HIGH_RISK ? 80 : 40,
                classification == RiskClassification.HIGH_RISK ? 80 : 40,
                classification.name(),
                Timestamp.from(ts));

        UUID alertId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO fraud_alerts (id, transaction_id, customer_id, risk_assessment_id, risk_score, risk_classification, severity, investigation_status, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'UNDER_INVESTIGATION', ?, ?)",
                alertId,
                txId,
                customerId,
                riskId,
                classification == RiskClassification.HIGH_RISK ? 80 : 40,
                classification.name(),
                classification == RiskClassification.HIGH_RISK ? "URGENT" : "STANDARD",
                Timestamp.from(ts),
                Timestamp.from(ts));

        return notificationService.createFor(
                customerId,
                alertId,
                txId,
                classification,
                new BigDecimal(amount),
                merchant);
    }

    private String token(UUID userId, String role) {
        Instant now = Instant.now();
        return jwtHelper.token(userId, role, now.minusSeconds(60), now.plusSeconds(3600));
    }
}
