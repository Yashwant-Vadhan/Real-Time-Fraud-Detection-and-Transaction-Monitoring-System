package com.frauddetection.transaction;

import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for D4 (admin transaction search) and D5 (admin transaction detail) (T2-007).
 */
class AdminTransactionQueryIT extends AbstractIntegrationTest {

    @Test
    void searchesByCustomerNameEmailMerchantExactIdAndFiltersWithBatchNamesAndWhitelistedSort() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer asha = testData.insertCustomer(testData.user()
                .name("Asha Raman")
                .email("asha.raman@example.test")
                .build());
        TestDataBuilders.TestCustomer ravi = testData.insertCustomer(testData.user()
                .name("Ravi Kumar")
                .email("ravi.kumar@example.test")
                .build());

        Instant t1 = clock.instant();
        Instant t2 = t1.plusSeconds(60);

        UUID txAsha = testData.insertTransaction(testData.transaction(asha.customerId())
                .amount("75000.00")
                .merchantName("Jewel Palace")
                .transactionType("CARD")
                .location("Dubai")
                .status("BLOCKED")
                .riskScore(65)
                .riskClassification("HIGH_RISK")
                .timestamp(t1)
                .build());
        UUID txRavi = testData.insertTransaction(testData.transaction(ravi.customerId())
                .amount("450.00")
                .merchantName("Grocery Mart")
                .transactionType("UPI")
                .location("Chennai")
                .status("APPROVED")
                .riskScore(0)
                .riskClassification("NORMAL")
                .timestamp(t2)
                .build());

        // Search by customer name
        mockMvc.perform(get("/api/v1/admin/transactions")
                        .header("Authorization", adminHeader)
                        .param("q", "raman"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(txAsha.toString()))
                .andExpect(jsonPath("$.content[0].customerName").value("Asha Raman"));

        // Search by customer email
        mockMvc.perform(get("/api/v1/admin/transactions")
                        .header("Authorization", adminHeader)
                        .param("q", "ravi.kumar@example"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(txRavi.toString()))
                .andExpect(jsonPath("$.content[0].customerName").value("Ravi Kumar"));

        // Search by merchant name (case/whitespace insensitive)
        mockMvc.perform(get("/api/v1/admin/transactions")
                        .header("Authorization", adminHeader)
                        .param("q", "  JEWEL  palace "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(txAsha.toString()));

        // Search by exact transaction UUID
        mockMvc.perform(get("/api/v1/admin/transactions")
                        .header("Authorization", adminHeader)
                        .param("q", txRavi.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(txRavi.toString()));

        // Filter by customerId + status + whitelisted sort
        mockMvc.perform(get("/api/v1/admin/transactions")
                        .header("Authorization", adminHeader)
                        .param("customerId", asha.customerId().toString())
                        .param("status", "BLOCKED")
                        .param("sort", "amount,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(txAsha.toString()));

        // Unknown sort field and oversized page rejected with 400
        mockMvc.perform(get("/api/v1/admin/transactions")
                        .header("Authorization", adminHeader)
                        .param("sort", "customerName,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/admin/transactions")
                        .header("Authorization", adminHeader)
                        .param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void returnsFullAdminDetailWithExplanationEvidenceAndConfigSnapshot() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Meera Nair")
                .email("meera.admin.detail@example.test")
                .build());
        UUID txId = testData.insertTransaction(testData.transaction(customer.customerId())
                .amount("75000.00")
                .merchantName("Jewel Palace")
                .status("BLOCKED")
                .riskScore(65)
                .riskClassification("HIGH_RISK")
                .build());

        String triggeredRulesJson = """
                [
                  {
                    "ruleCode": "HIGH_VALUE",
                    "ruleName": "High-value transaction",
                    "weight": 30,
                    "contribution": 30,
                    "reason": "Amount ₹75,000.00 exceeds the absolute limit ₹50,000.00.",
                    "customerSummary": "This amount is unusually high.",
                    "evidence": {"amount": "75000.00", "absoluteLimit": "50000.00"}
                  }
                ]
                """;
        String snapshotJson = """
                {"rules":{},"thresholds":{"suspiciousMin":30,"highRiskMin":60}}
                """;
        jdbcTemplate.update(
                "INSERT INTO risk_assessments (id, transaction_id, risk_score, raw_score, classification, "
                        + "triggered_rules, explanation, config_snapshot, assessed_at) "
                        + "VALUES (?, ?, 65, 65, 'HIGH_RISK', CAST(? AS jsonb), "
                        + "'Risk score 65/100 (HIGH_RISK); status BLOCKED.', CAST(? AS jsonb), ?)",
                UUID.randomUUID(), txId, triggeredRulesJson, snapshotJson, Timestamp.from(clock.instant()));

        mockMvc.perform(get("/api/v1/admin/transactions/{id}", txId)
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(txId.toString()))
                .andExpect(jsonPath("$.customerName").value("Meera Nair"))
                .andExpect(jsonPath("$.alertId").value((Object) null))
                .andExpect(jsonPath("$.riskAssessment.riskScore").value(65))
                .andExpect(jsonPath("$.riskAssessment.rawScore").value(65))
                .andExpect(jsonPath("$.riskAssessment.explanation")
                        .value("Risk score 65/100 (HIGH_RISK); status BLOCKED."))
                .andExpect(jsonPath("$.riskAssessment.configSnapshot.thresholds.suspiciousMin").value(30))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].weight").value(30))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].contribution").value(30))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].reason")
                        .value("Amount ₹75,000.00 exceeds the absolute limit ₹50,000.00."))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].evidence.absoluteLimit").value("50000.00"));

        mockMvc.perform(get("/api/v1/admin/transactions/{id}", UUID.randomUUID())
                        .header("Authorization", adminHeader))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void rejectsCustomerTokenWith403AndAnonymousWith401() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        mockMvc.perform(get("/api/v1/admin/transactions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/admin/transactions")
                        .header("Authorization", customerHeader))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/admin/transactions/{id}", UUID.randomUUID())
                        .header("Authorization", customerHeader))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
