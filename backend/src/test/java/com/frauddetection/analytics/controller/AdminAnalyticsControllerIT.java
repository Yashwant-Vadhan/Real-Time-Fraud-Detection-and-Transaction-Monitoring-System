package com.frauddetection.analytics.controller;

import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminAnalyticsControllerIT extends AbstractIntegrationTest {

    @Test
    void anonymousGets401AndCustomerGets403() throws Exception {
        var customer = testData.insertCustomer(
                testData.user().email("cust-ana@example.com").build());

        mockMvc.perform(get("/api/v1/admin/analytics/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/admin/analytics/summary")
                        .header("Authorization", "Bearer " + token(customer.userId(), "CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void summaryDistributionAndTrendMatchSeededDataInAsiaKolkata() throws Exception {
        var adminId = testData.insertUser(
                testData.user().email("admin-ana@fraud.local").role("ADMIN").build());
        var customer = testData.insertCustomer(
                testData.user().email("cust2-ana@example.com").build());

        // Set clock to 2026-12-04T09:00:00Z (14:30 IST on 2026-12-04)
        Instant dec4Ist = Instant.parse("2026-12-04T09:00:00Z");
        // 2026-12-03T19:00:00Z is 2026-12-04 00:30 IST -> must bucket into 2026-12-04
        Instant dec4EarlyIst = Instant.parse("2026-12-03T19:00:00Z");
        // 2026-12-02T10:00:00Z is 2026-12-02 15:30 IST -> must bucket into 2026-12-02
        Instant dec2Ist = Instant.parse("2026-12-02T10:00:00Z");

        UUID tx1 = testData.insertTransaction(testData.transaction(customer.customerId())
                .amount(new BigDecimal("250.00"))
                .status("APPROVED")
                .riskScore(10)
                .riskClassification("NORMAL")
                .timestamp(dec2Ist)
                .build());

        UUID tx2 = testData.insertTransaction(testData.transaction(customer.customerId())
                .amount(new BigDecimal("5000.00"))
                .status("FLAGGED")
                .riskScore(45)
                .riskClassification("SUSPICIOUS")
                .timestamp(dec4EarlyIst)
                .build());

        UUID tx3 = testData.insertTransaction(testData.transaction(customer.customerId())
                .amount(new BigDecimal("75000.00"))
                .status("BLOCKED")
                .riskScore(85)
                .riskClassification("HIGH_RISK")
                .timestamp(dec4Ist)
                .build());

        // Seed risk_assessments + fraud_alerts for tx2 (CONFIRMED_FRAUD) and tx3 (UNDER_INVESTIGATION)
        insertRiskAndAlert(tx2, customer.customerId(), 45, "SUSPICIOUS", "STANDARD", "CONFIRMED_FRAUD", dec4EarlyIst);
        insertRiskAndAlert(tx3, customer.customerId(), 85, "HIGH_RISK", "URGENT", "UNDER_INVESTIGATION", dec4Ist);

        String adminToken = token(adminId, "ADMIN");

        // D1 summary
        mockMvc.perform(get("/api/v1/admin/analytics/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTransactions").value(3))
                .andExpect(jsonPath("$.approved").value(1))
                .andExpect(jsonPath("$.flagged").value(1))
                .andExpect(jsonPath("$.blocked").value(1))
                .andExpect(jsonPath("$.normal").value(1))
                .andExpect(jsonPath("$.suspicious").value(1))
                .andExpect(jsonPath("$.highRisk").value(1))
                .andExpect(jsonPath("$.openAlerts").value(1))
                .andExpect(jsonPath("$.confirmedFraud").value(1))
                .andExpect(jsonPath("$.falsePositive").value(0));

        // D1 summary with date filter (Dec 4 IST only -> tx2 + tx3)
        mockMvc.perform(get("/api/v1/admin/analytics/summary")
                        .param("from", dec4EarlyIst.toString())
                        .param("to", dec4Ist.toString())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTransactions").value(2))
                .andExpect(jsonPath("$.normal").value(0))
                .andExpect(jsonPath("$.suspicious").value(1))
                .andExpect(jsonPath("$.highRisk").value(1));

        // D2 risk distribution
        mockMvc.perform(get("/api/v1/admin/analytics/risk-distribution")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].classification").value("NORMAL"))
                .andExpect(jsonPath("$[0].count").value(1))
                .andExpect(jsonPath("$[1].classification").value("SUSPICIOUS"))
                .andExpect(jsonPath("$[1].count").value(1))
                .andExpect(jsonPath("$[2].classification").value("HIGH_RISK"))
                .andExpect(jsonPath("$[2].count").value(1));

        // D3 trend (days=3: Dec 2 = 1, Dec 3 = 0, Dec 4 = 2 in Asia/Kolkata)
        mockMvc.perform(get("/api/v1/admin/analytics/trend")
                        .param("days", "3")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].date").value("2026-12-02"))
                .andExpect(jsonPath("$[0].total").value(1))
                .andExpect(jsonPath("$[0].normal").value(1))
                .andExpect(jsonPath("$[1].date").value("2026-12-03"))
                .andExpect(jsonPath("$[1].total").value(0))
                .andExpect(jsonPath("$[2].date").value("2026-12-04"))
                .andExpect(jsonPath("$[2].total").value(2))
                .andExpect(jsonPath("$[2].suspicious").value(1))
                .andExpect(jsonPath("$[2].highRisk").value(1));
    }

    private void insertRiskAndAlert(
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

        jdbcTemplate.update(
                "INSERT INTO fraud_alerts (id, transaction_id, customer_id, risk_assessment_id, risk_score, risk_classification, severity, investigation_status, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(),
                txId,
                customerId,
                riskId,
                score,
                classification,
                severity,
                invStatus,
                Timestamp.from(ts),
                Timestamp.from(ts));
    }

    private String token(UUID userId, String role) {
        Instant now = Instant.now();
        return jwtHelper.token(userId, role, now.minusSeconds(60), now.plusSeconds(3600));
    }
}
