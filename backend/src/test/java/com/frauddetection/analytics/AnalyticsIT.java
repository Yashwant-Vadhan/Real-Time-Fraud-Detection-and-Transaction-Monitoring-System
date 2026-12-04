package com.frauddetection.analytics;

import com.frauddetection.notification.domain.Notification;
import com.frauddetection.notification.service.NotificationService;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Comprehensive integration tests for admin analytics (D1-D3) and customer overview (C2) (T4-019).
 */
class AnalyticsIT extends AbstractIntegrationTest {

    @Autowired
    private NotificationService notificationService;

    @Test
    void emptyDatabaseAndEmptyDateRangesReturnZeroedMetricsAndRejectInvalidParams() throws Exception {
        var adminId = testData.insertUser(
                testData.user().email("admin-empty-ana@fraud.local").role("ADMIN").build());
        var customer = testData.insertCustomer(
                testData.user().email("cust-empty-ana@example.com").build());

        String adminToken = token(adminId, "ADMIN");
        String custToken = token(customer.userId(), "CUSTOMER");

        // D1 empty summary
        mockMvc.perform(get("/api/v1/admin/analytics/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTransactions").value(0))
                .andExpect(jsonPath("$.approved").value(0))
                .andExpect(jsonPath("$.flagged").value(0))
                .andExpect(jsonPath("$.blocked").value(0))
                .andExpect(jsonPath("$.normal").value(0))
                .andExpect(jsonPath("$.suspicious").value(0))
                .andExpect(jsonPath("$.highRisk").value(0))
                .andExpect(jsonPath("$.openAlerts").value(0))
                .andExpect(jsonPath("$.confirmedFraud").value(0))
                .andExpect(jsonPath("$.falsePositive").value(0));

        // D2 empty risk distribution
        mockMvc.perform(get("/api/v1/admin/analytics/risk-distribution")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].count").value(0))
                .andExpect(jsonPath("$[1].count").value(0))
                .andExpect(jsonPath("$[2].count").value(0));

        // D3 empty 7-day trend
        mockMvc.perform(get("/api/v1/admin/analytics/trend")
                        .param("days", "7")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[0].total").value(0))
                .andExpect(jsonPath("$[6].total").value(0));

        // C2 empty customer overview
        mockMvc.perform(get("/api/v1/customer/overview")
                        .header("Authorization", "Bearer " + custToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.total").value(0))
                .andExpect(jsonPath("$.totalApprovedAmount").value(0))
                .andExpect(jsonPath("$.trend", hasSize(14)))
                .andExpect(jsonPath("$.recentTransactions", hasSize(0)))
                .andExpect(jsonPath("$.unreadNotifications").value(0))
                .andExpect(jsonPath("$.openAlerts").value(0));

        // Invalid range & days bounds
        mockMvc.perform(get("/api/v1/admin/analytics/summary")
                        .param("from", "2026-12-04T12:00:00Z")
                        .param("to", "2026-12-04T10:00:00Z")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/admin/analytics/trend")
                        .param("days", "91")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void buckets2330And0030AsiaKolkataIntoDifferentDaysAcrossD3AndC2() throws Exception {
        var adminId = testData.insertUser(
                testData.user().email("admin-tz-ana@fraud.local").role("ADMIN").build());
        var custA = testData.insertCustomer(testData.user().email("cust-tz-a@example.com").build());
        var custB = testData.insertCustomer(testData.user().email("cust-tz-b@example.com").build());

        // Both timestamps are 2026-12-03 in UTC, but straddle midnight in Asia/Kolkata (+05:30):
        // 2026-12-03T18:00:00Z == 2026-12-03 23:30:00 IST -> bucket 2026-12-03
        // 2026-12-03T19:00:00Z == 2026-12-04 00:30:00 IST -> bucket 2026-12-04
        Instant ist2330OnDec3 = Instant.parse("2026-12-03T18:00:00Z");
        Instant ist0030OnDec4 = Instant.parse("2026-12-03T19:00:00Z");

        testData.insertTransaction(testData.transaction(custA.customerId())
                .amount(new BigDecimal("400.00"))
                .merchantName("LateNightShop")
                .status("APPROVED")
                .riskScore(5)
                .riskClassification("NORMAL")
                .timestamp(ist2330OnDec3)
                .build());

        UUID txDec4A = testData.insertTransaction(testData.transaction(custA.customerId())
                .amount(new BigDecimal("3500.00"))
                .merchantName("EarlyMorningShop")
                .status("FLAGGED")
                .riskScore(42)
                .riskClassification("SUSPICIOUS")
                .timestamp(ist0030OnDec4)
                .build());
        UUID alertDec4A = insertRiskAndAlert(
                txDec4A, custA.customerId(), 42, "SUSPICIOUS", "STANDARD", "FALSE_POSITIVE", ist0030OnDec4);
        Notification nA = notificationService.createFor(
                custA.customerId(), alertDec4A, txDec4A, RiskClassification.SUSPICIOUS,
                new BigDecimal("3500.00"), "EarlyMorningShop");
        notificationService.markAsRead(nA.getId(), custA.customerId());

        // Customer B transaction on Dec 4 IST (must appear in D1-D3, NEVER in A's C2)
        UUID txDec4B = testData.insertTransaction(testData.transaction(custB.customerId())
                .amount(new BigDecimal("90000.00"))
                .merchantName("CustBHighRisk")
                .status("BLOCKED")
                .riskScore(90)
                .riskClassification("HIGH_RISK")
                .timestamp(ist0030OnDec4)
                .build());
        UUID alertDec4B = insertRiskAndAlert(
                txDec4B, custB.customerId(), 90, "HIGH_RISK", "URGENT", "UNDER_INVESTIGATION", ist0030OnDec4);
        notificationService.createFor(
                custB.customerId(), alertDec4B, txDec4B, RiskClassification.HIGH_RISK,
                new BigDecimal("90000.00"), "CustBHighRisk");

        String adminToken = token(adminId, "ADMIN");

        // D1 summary combines A and B
        mockMvc.perform(get("/api/v1/admin/analytics/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTransactions").value(3))
                .andExpect(jsonPath("$.approved").value(1))
                .andExpect(jsonPath("$.flagged").value(1))
                .andExpect(jsonPath("$.blocked").value(1))
                .andExpect(jsonPath("$.openAlerts").value(1))
                .andExpect(jsonPath("$.falsePositive").value(1))
                .andExpect(jsonPath("$.confirmedFraud").value(0));

        // D3 trend separates 23:30 IST (Dec 3) and 00:30 IST (Dec 4)
        mockMvc.perform(get("/api/v1/admin/analytics/trend")
                        .param("days", "2")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].date").value("2026-12-03"))
                .andExpect(jsonPath("$[0].total").value(1))
                .andExpect(jsonPath("$[0].normal").value(1))
                .andExpect(jsonPath("$[1].date").value("2026-12-04"))
                .andExpect(jsonPath("$[1].total").value(2))
                .andExpect(jsonPath("$[1].suspicious").value(1))
                .andExpect(jsonPath("$[1].highRisk").value(1));

        // C2 for Customer A: excludes Customer B, separates Dec 3 and Dec 4 IST
        mockMvc.perform(get("/api/v1/customer/overview")
                        .header("Authorization", "Bearer " + token(custA.userId(), "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.total").value(2))
                .andExpect(jsonPath("$.totals.approved").value(1))
                .andExpect(jsonPath("$.totals.flagged").value(1))
                .andExpect(jsonPath("$.totals.blocked").value(0))
                .andExpect(jsonPath("$.totalApprovedAmount").value(400.0))
                .andExpect(jsonPath("$.trend", hasSize(14)))
                .andExpect(jsonPath("$.trend[12].date").value("2026-12-03"))
                .andExpect(jsonPath("$.trend[12].count").value(1))
                .andExpect(jsonPath("$.trend[12].amount").value(400.0))
                .andExpect(jsonPath("$.trend[13].date").value("2026-12-04"))
                .andExpect(jsonPath("$.trend[13].count").value(1))
                .andExpect(jsonPath("$.trend[13].amount").value(0.0))
                .andExpect(jsonPath("$.recentTransactions", hasSize(2)))
                .andExpect(jsonPath("$.unreadNotifications").value(0))
                .andExpect(jsonPath("$.openAlerts").value(0));

        // C2 for Customer B: excludes Customer A
        mockMvc.perform(get("/api/v1/customer/overview")
                        .header("Authorization", "Bearer " + token(custB.userId(), "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.total").value(1))
                .andExpect(jsonPath("$.totals.blocked").value(1))
                .andExpect(jsonPath("$.totalApprovedAmount").value(0.0))
                .andExpect(jsonPath("$.recentTransactions", hasSize(1)))
                .andExpect(jsonPath("$.recentTransactions[0].merchantName").value("CustBHighRisk"))
                .andExpect(jsonPath("$.unreadNotifications").value(1))
                .andExpect(jsonPath("$.openAlerts").value(1));
    }

    private UUID insertRiskAndAlert(
            UUID txId,
            UUID customerId,
            int score,
            String classification,
            String severity,
            String invStatus,
            Instant ts) {
        UUID riskId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO risk_assessments (id, transaction_id, risk_score, raw_score, classification, triggered_rules, explanation, config_snapshot, assessed_at) "
                        + "VALUES (?, ?, ?, ?, ?, CAST('[]' AS jsonb), 'Test explanation', CAST('{}' AS jsonb), ?)",
                riskId,
                txId,
                score,
                score,
                classification,
                Timestamp.from(ts));

        UUID alertId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO fraud_alerts (id, transaction_id, customer_id, risk_assessment_id, risk_score, risk_classification, severity, investigation_status, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                alertId,
                txId,
                customerId,
                riskId,
                score,
                classification,
                severity,
                invStatus,
                Timestamp.from(ts),
                Timestamp.from(ts));
        return alertId;
    }

    private String token(UUID userId, String role) {
        Instant now = Instant.now();
        return jwtHelper.token(userId, role, now.minusSeconds(60), now.plusSeconds(3600));
    }
}
