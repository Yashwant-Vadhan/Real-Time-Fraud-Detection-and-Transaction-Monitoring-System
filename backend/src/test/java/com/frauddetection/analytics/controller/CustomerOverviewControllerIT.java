package com.frauddetection.analytics.controller;

import com.frauddetection.notification.service.NotificationService;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerOverviewControllerIT extends AbstractIntegrationTest {

    @Autowired
    private NotificationService notificationService;

    @Test
    void anonymousGets401AndAdminGets403() throws Exception {
        var adminId = testData.insertUser(
                testData.user().email("admin-ov@fraud.local").role("ADMIN").build());

        mockMvc.perform(get("/api/v1/customer/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/customer/overview")
                        .header("Authorization", "Bearer " + token(adminId, "ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void returnsCustomerScopedTotalsDistributionTrendRecent5AndCounts() throws Exception {
        var custA = testData.insertCustomer(testData.user().email("cust-a-ov@example.com").build());
        var custB = testData.insertCustomer(testData.user().email("cust-b-ov@example.com").build());

        Instant base = Instant.parse("2026-12-04T09:00:00Z");

        // 4 approved NORMAL transactions for Customer A (total approved = 1000.00)
        for (int i = 0; i < 4; i++) {
            testData.insertTransaction(testData.transaction(custA.customerId())
                    .amount(new BigDecimal("250.00"))
                    .merchantName("Merchant-" + i)
                    .status("APPROVED")
                    .riskScore(10)
                    .riskClassification("NORMAL")
                    .timestamp(base.minus(i + 1L, ChronoUnit.HOURS))
                    .build());
        }

        // 1 FLAGGED SUSPICIOUS transaction for A -> 1 open alert + 1 unread notification
        UUID txFlagged = testData.insertTransaction(testData.transaction(custA.customerId())
                .amount(new BigDecimal("5000.00"))
                .merchantName("FlaggedShop")
                .status("FLAGGED")
                .riskScore(45)
                .riskClassification("SUSPICIOUS")
                .timestamp(base.minus(30, ChronoUnit.MINUTES))
                .build());
        UUID alertFlagged = insertRiskAndAlert(
                txFlagged, custA.customerId(), 45, "SUSPICIOUS", "STANDARD", "UNDER_INVESTIGATION", base);
        notificationService.createFor(
                custA.customerId(), alertFlagged, txFlagged, RiskClassification.SUSPICIOUS,
                new BigDecimal("5000.00"), "FlaggedShop");

        // 1 BLOCKED HIGH_RISK transaction for A (CONFIRMED_FRAUD, so NOT open alert; 2nd unread notification)
        UUID txBlocked = testData.insertTransaction(testData.transaction(custA.customerId())
                .amount(new BigDecimal("80000.00"))
                .merchantName("BlockedShop")
                .status("BLOCKED")
                .riskScore(85)
                .riskClassification("HIGH_RISK")
                .timestamp(base)
                .build());
        UUID alertBlocked = insertRiskAndAlert(
                txBlocked, custA.customerId(), 85, "HIGH_RISK", "URGENT", "CONFIRMED_FRAUD", base);
        notificationService.createFor(
                custA.customerId(), alertBlocked, txBlocked, RiskClassification.HIGH_RISK,
                new BigDecimal("80000.00"), "BlockedShop");

        // Customer B data that must NOT leak into Customer A's overview
        UUID txB = testData.insertTransaction(testData.transaction(custB.customerId())
                .amount(new BigDecimal("99999.00"))
                .merchantName("OtherCustomerShop")
                .status("APPROVED")
                .riskScore(10)
                .riskClassification("NORMAL")
                .timestamp(base)
                .build());
        UUID alertB = insertRiskAndAlert(
                txB, custB.customerId(), 50, "SUSPICIOUS", "STANDARD", "UNDER_INVESTIGATION", base);
        notificationService.createFor(
                custB.customerId(), alertB, txB, RiskClassification.SUSPICIOUS,
                new BigDecimal("99999.00"), "OtherCustomerShop");

        mockMvc.perform(get("/api/v1/customer/overview")
                        .header("Authorization", "Bearer " + token(custA.userId(), "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.total").value(6))
                .andExpect(jsonPath("$.totals.approved").value(4))
                .andExpect(jsonPath("$.totals.flagged").value(1))
                .andExpect(jsonPath("$.totals.blocked").value(1))
                .andExpect(jsonPath("$.totalApprovedAmount").value(1000.0))
                .andExpect(jsonPath("$.riskDistribution", hasSize(3)))
                .andExpect(jsonPath("$.riskDistribution[0].classification").value("NORMAL"))
                .andExpect(jsonPath("$.riskDistribution[0].count").value(4))
                .andExpect(jsonPath("$.riskDistribution[1].classification").value("SUSPICIOUS"))
                .andExpect(jsonPath("$.riskDistribution[1].count").value(1))
                .andExpect(jsonPath("$.riskDistribution[2].classification").value("HIGH_RISK"))
                .andExpect(jsonPath("$.riskDistribution[2].count").value(1))
                .andExpect(jsonPath("$.trend", hasSize(14)))
                .andExpect(jsonPath("$.trend[13].date").value("2026-12-04"))
                .andExpect(jsonPath("$.trend[13].count").value(6))
                .andExpect(jsonPath("$.trend[13].amount").value(1000.0))
                .andExpect(jsonPath("$.recentTransactions", hasSize(5)))
                .andExpect(jsonPath("$.recentTransactions[0].merchantName").value("BlockedShop"))
                .andExpect(jsonPath("$.recentTransactions[0].customerName").doesNotExist())
                .andExpect(jsonPath("$.unreadNotifications").value(2))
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
