package com.frauddetection.customer;

import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for admin customer endpoints D12, D13, and D14 (T4-011).
 */
class AdminCustomerControllerIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void enforcesAdminAuthorizationAndFiltersCustomersWithBatchCounts() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer asha = testData.insertCustomer(testData.user()
                .name("Asha Ramesh")
                .email("asha.cust@example.test")
                .registeredLocation("Chennai")
                .enabled(true)
                .build());
        TestDataBuilders.TestCustomer vikram = testData.insertCustomer(testData.user()
                .name("Vikram Nair")
                .email("vikram.cust@example.test")
                .registeredLocation("Mumbai")
                .enabled(false)
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(asha.userId()));

        testData.insertTransaction(testData.transaction(asha.customerId())
                .amount(new BigDecimal("1200.00"))
                .status("APPROVED")
                .riskClassification("NORMAL")
                .riskScore(0)
                .build());
        UUID tx2 = testData.insertTransaction(testData.transaction(asha.customerId())
                .amount(new BigDecimal("60000.00"))
                .status("FLAGGED")
                .riskClassification("SUSPICIOUS")
                .riskScore(50)
                .build());
        insertAlert(tx2, asha.customerId(), 50, "SUSPICIOUS", "STANDARD");

        // Security checks: anonymous 401, customer 403
        mockMvc.perform(get("/api/v1/admin/customers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/customers").header("Authorization", customerHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/customers/{id}", asha.customerId()).header("Authorization", customerHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/customers/{id}/transactions", asha.customerId())
                        .header("Authorization", customerHeader))
                .andExpect(status().isForbidden());

        // D12: list all customers
        mockMvc.perform(get("/api/v1/admin/customers")
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // D12: filter by q + enabled
        mockMvc.perform(get("/api/v1/admin/customers")
                        .header("Authorization", adminHeader)
                        .param("q", "asha")
                        .param("enabled", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(asha.customerId().toString()))
                .andExpect(jsonPath("$.content[0].name").value("Asha Ramesh"))
                .andExpect(jsonPath("$.content[0].email").value("asha.cust@example.test"))
                .andExpect(jsonPath("$.content[0].registeredLocation").value("Chennai"))
                .andExpect(jsonPath("$.content[0].enabled").value(true))
                .andExpect(jsonPath("$.content[0].transactionCount").value(2))
                .andExpect(jsonPath("$.content[0].alertCount").value(1));

        // D12: filter by enabled=false returns disabled customer with zero counts
        mockMvc.perform(get("/api/v1/admin/customers")
                        .header("Authorization", adminHeader)
                        .param("enabled", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(vikram.customerId().toString()))
                .andExpect(jsonPath("$.content[0].enabled").value(false))
                .andExpect(jsonPath("$.content[0].transactionCount").value(0))
                .andExpect(jsonPath("$.content[0].alertCount").value(0));
    }

    @Test
    void returnsCustomerDetailStatisticsAndFilteredTransactions() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Kavya Iyer")
                .email("kavya.stats@example.test")
                .registeredLocation("Bengaluru")
                .build());

        jdbcTemplate.update("UPDATE users SET last_login_at = ?::timestamptz WHERE id = ?",
                clock.instant().minusSeconds(300).toString(), customer.userId());

        // 2 APPROVED/NORMAL (1500.50 + 2499.50 = 4000.00), 1 FLAGGED/SUSPICIOUS, 1 BLOCKED/HIGH_RISK
        testData.insertTransaction(testData.transaction(customer.customerId())
                .amount(new BigDecimal("1500.50"))
                .transactionType("UPI")
                .status("APPROVED")
                .riskClassification("NORMAL")
                .riskScore(0)
                .build());
        testData.insertTransaction(testData.transaction(customer.customerId())
                .amount(new BigDecimal("2499.50"))
                .transactionType("CARD")
                .status("APPROVED")
                .riskClassification("NORMAL")
                .riskScore(15)
                .build());
        UUID flaggedTx = testData.insertTransaction(testData.transaction(customer.customerId())
                .amount(new BigDecimal("55000.00"))
                .transactionType("CARD")
                .status("FLAGGED")
                .riskClassification("SUSPICIOUS")
                .riskScore(50)
                .build());
        UUID blockedTx = testData.insertTransaction(testData.transaction(customer.customerId())
                .amount(new BigDecimal("95000.00"))
                .transactionType("CARD")
                .status("BLOCKED")
                .riskClassification("HIGH_RISK")
                .riskScore(75)
                .build());
        insertAlert(flaggedTx, customer.customerId(), 50, "SUSPICIOUS", "STANDARD");
        insertAlert(blockedTx, customer.customerId(), 75, "HIGH_RISK", "URGENT");

        // D13: detail with statistics
        mockMvc.perform(get("/api/v1/admin/customers/{id}", customer.customerId())
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customer.customerId().toString()))
                .andExpect(jsonPath("$.name").value("Kavya Iyer"))
                .andExpect(jsonPath("$.transactionCount").value(4))
                .andExpect(jsonPath("$.alertCount").value(2))
                .andExpect(jsonPath("$.lastLoginAt").isNotEmpty())
                .andExpect(jsonPath("$.stats.byClassification.normal").value(2))
                .andExpect(jsonPath("$.stats.byClassification.suspicious").value(1))
                .andExpect(jsonPath("$.stats.byClassification.highRisk").value(1))
                .andExpect(jsonPath("$.stats.byStatus.approved").value(2))
                .andExpect(jsonPath("$.stats.byStatus.flagged").value(1))
                .andExpect(jsonPath("$.stats.byStatus.blocked").value(1))
                .andExpect(jsonPath("$.stats.totalApprovedAmount").value(4000.00));

        // D14: filtered transactions for customer
        mockMvc.perform(get("/api/v1/admin/customers/{id}/transactions", customer.customerId())
                        .header("Authorization", adminHeader)
                        .param("status", "BLOCKED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(blockedTx.toString()))
                .andExpect(jsonPath("$.content[0].status").value("BLOCKED"));

        // 404 NOT_FOUND for unknown customer on D13 & D14
        UUID unknown = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/admin/customers/{id}", unknown).header("Authorization", adminHeader))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(get("/api/v1/admin/customers/{id}/transactions", unknown).header("Authorization", adminHeader))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private void insertAlert(
            UUID transactionId,
            UUID customerId,
            int riskScore,
            String riskClassification,
            String severity) {
        Timestamp now = Timestamp.from(clock.instant());
        UUID assessmentId = UUID.randomUUID();
        jdbcTemplate.update("""
                        INSERT INTO risk_assessments (
                            id, transaction_id, risk_score, raw_score, classification,
                            triggered_rules, explanation, config_snapshot, assessed_at
                        ) VALUES (?, ?, ?, ?, ?, '[]'::jsonb, 'Test assessment', '{}'::jsonb, ?)
                        """,
                assessmentId,
                transactionId,
                riskScore,
                riskScore,
                riskClassification,
                now);
        jdbcTemplate.update("""
                        INSERT INTO fraud_alerts (
                            id, transaction_id, customer_id, risk_assessment_id, risk_score, risk_classification,
                            severity, investigation_status, created_at, updated_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, 'UNDER_INVESTIGATION', ?, ?)
                        """,
                UUID.randomUUID(),
                transactionId,
                customerId,
                assessmentId,
                riskScore,
                riskClassification,
                severity,
                now,
                now);
    }
}
