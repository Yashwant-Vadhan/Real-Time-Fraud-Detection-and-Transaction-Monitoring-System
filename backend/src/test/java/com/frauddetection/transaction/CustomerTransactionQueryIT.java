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
 * Integration tests for C3 (customer transaction list) and C4 (customer transaction detail) (T2-006).
 */
class CustomerTransactionQueryIT extends AbstractIntegrationTest {

    @Test
    void listsOnlyOwnTransactionsWithFiltersInclusiveDateRangePaginationAndWhitelistedSort() throws Exception {
        TestDataBuilders.TestCustomer customerA = testData.insertCustomer(testData.user()
                .email("cust.a.txn@example.test")
                .build());
        TestDataBuilders.TestCustomer customerB = testData.insertCustomer(testData.user()
                .email("cust.b.txn@example.test")
                .build());

        Instant t1 = clock.instant();
        Instant t2 = t1.plusSeconds(60);
        Instant t3 = t1.plusSeconds(120);

        UUID tx1 = testData.insertTransaction(testData.transaction(customerA.customerId())
                .amount("250.00")
                .merchantName("Grocery Mart")
                .transactionType("UPI")
                .status("APPROVED")
                .riskScore(0)
                .riskClassification("NORMAL")
                .timestamp(t1)
                .build());
        UUID tx2 = testData.insertTransaction(testData.transaction(customerA.customerId())
                .amount("35000.00")
                .merchantName("Electro World")
                .transactionType("CARD")
                .status("FLAGGED")
                .riskScore(45)
                .riskClassification("SUSPICIOUS")
                .timestamp(t2)
                .build());
        UUID tx3 = testData.insertTransaction(testData.transaction(customerA.customerId())
                .amount("75000.00")
                .merchantName("Jewel Palace")
                .transactionType("CARD")
                .status("BLOCKED")
                .riskScore(80)
                .riskClassification("HIGH_RISK")
                .timestamp(t3)
                .build());

        // Customer B's transaction must never appear in Customer A's list
        testData.insertTransaction(testData.transaction(customerB.customerId())
                .amount("999.00")
                .merchantName("Other Merchant")
                .timestamp(t3.plusSeconds(30))
                .build());

        String headerA = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerA.userId()));

        // Default order: newest first (t3, t2, t1) and customerName omitted
        mockMvc.perform(get("/api/v1/customer/transactions")
                        .header("Authorization", headerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[0].id").value(tx3.toString()))
                .andExpect(jsonPath("$.content[1].id").value(tx2.toString()))
                .andExpect(jsonPath("$.content[2].id").value(tx1.toString()))
                .andExpect(jsonPath("$.content[0].customerName").doesNotExist())
                .andExpect(jsonPath("$.content[0].currency").value("INR"));

        // Filters: status + riskClassification + transactionType
        mockMvc.perform(get("/api/v1/customer/transactions")
                        .header("Authorization", headerA)
                        .param("status", "FLAGGED")
                        .param("riskClassification", "SUSPICIOUS")
                        .param("transactionType", "CARD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(tx2.toString()));

        // Inclusive from/to boundaries
        mockMvc.perform(get("/api/v1/customer/transactions")
                        .header("Authorization", headerA)
                        .param("from", t1.toString())
                        .param("to", t2.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(tx2.toString()))
                .andExpect(jsonPath("$.content[1].id").value(tx1.toString()));

        // Pagination + whitelisted sort by amount ascending
        mockMvc.perform(get("/api/v1/customer/transactions")
                        .header("Authorization", headerA)
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "amount,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].id").value(tx1.toString()))
                .andExpect(jsonPath("$.content[1].id").value(tx2.toString()));

        // Max allowed size 100 succeeds
        mockMvc.perform(get("/api/v1/customer/transactions")
                        .header("Authorization", headerA)
                        .param("size", "100")
                        .param("sort", "riskScore,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.content[0].id").value(tx3.toString()));
    }

    @Test
    void rejectsUnknownSortFieldSizeAbove100AndInvertedDateRangeWith400() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());
        String header = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        mockMvc.perform(get("/api/v1/customer/transactions")
                        .header("Authorization", header)
                        .param("sort", "merchantName,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/customer/transactions")
                        .header("Authorization", header)
                        .param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/customer/transactions")
                        .header("Authorization", header)
                        .param("from", clock.instant().plusSeconds(60).toString())
                        .param("to", clock.instant().toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void returnsCustomerSafeDetailForOwnTransactionAnd404ForForeignTransaction() throws Exception {
        TestDataBuilders.TestCustomer customerA = testData.insertCustomer(testData.user()
                .email("owner.a@example.test")
                .build());
        TestDataBuilders.TestCustomer customerB = testData.insertCustomer(testData.user()
                .email("other.b@example.test")
                .build());

        UUID txnA = testData.insertTransaction(testData.transaction(customerA.customerId())
                .amount("75000.00")
                .merchantName("Jewel Palace")
                .transactionType("CARD")
                .location("Dubai")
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
                        + "'Admin-only explanation text', CAST(? AS jsonb), ?)",
                UUID.randomUUID(), txnA, triggeredRulesJson, snapshotJson, Timestamp.from(clock.instant()));

        String headerA = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerA.userId()));
        String headerB = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerB.userId()));

        // Owner gets customer-safe detail (admin-only fields never exposed)
        mockMvc.perform(get("/api/v1/customer/transactions/{id}", txnA)
                        .header("Authorization", headerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(txnA.toString()))
                .andExpect(jsonPath("$.customerName").doesNotExist())
                .andExpect(jsonPath("$.alertId").value((Object) null))
                .andExpect(jsonPath("$.riskAssessment.riskScore").value(65))
                .andExpect(jsonPath("$.riskAssessment.classification").value("HIGH_RISK"))
                .andExpect(jsonPath("$.riskAssessment.rawScore").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.explanation").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.configSnapshot").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].ruleCode").value("HIGH_VALUE"))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].customerSummary")
                        .value("This amount is unusually high."))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].reason").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].weight").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].evidence").doesNotExist());

        // Customer B requesting Customer A's transaction gets 404 (no existence leak)
        mockMvc.perform(get("/api/v1/customer/transactions/{id}", txnA)
                        .header("Authorization", headerB))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        // Non-existent transaction ID also gets 404
        mockMvc.perform(get("/api/v1/customer/transactions/{id}", UUID.randomUUID())
                        .header("Authorization", headerA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void enforcesAuthAndCustomerRoleOnTransactionQueryEndpoints() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        mockMvc.perform(get("/api/v1/customer/transactions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/customer/transactions")
                        .header("Authorization", adminHeader))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
