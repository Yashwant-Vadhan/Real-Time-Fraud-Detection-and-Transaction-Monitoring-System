package com.frauddetection.transaction;

import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end screening pipeline integration tests through the REST API (T3-020):
 * persisted assessment content, status vs classification separation, score capping,
 * immutability across config updates, atomic rollback on injected failure, and role-specific views.
 */
class PipelineIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private TransactionRepository transactionRepository;

    @MockitoSpyBean
    private RiskAssessmentRepository riskAssessmentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void normalTransactionPersistsApprovedStatusNormalClassificationAndCompleteAssessment() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Ananya Rao")
                .email("ananya.pipe@example.test")
                .registeredLocation("Chennai")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        MvcResult createResult = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 1250.00,
                                  "merchantName": "Coffee   Corner",
                                  "transactionType": "UPI",
                                  "location": "Chennai"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.riskClassification").value("NORMAL"))
                .andExpect(jsonPath("$.riskScore").value(0))
                .andExpect(jsonPath("$.customerName").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.rawScore").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.explanation").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.configSnapshot").doesNotExist())
                .andReturn();

        UUID txId = UUID.fromString(OBJECT_MAPPER.readTree(createResult.getResponse().getContentAsString())
                .get("id").asString());

        Transaction tx = transactionRepository.findById(txId).orElseThrow();
        assertThat(tx.getStatus()).isEqualTo(TransactionStatus.APPROVED);
        assertThat(tx.getRiskClassification()).isEqualTo(com.frauddetection.transaction.domain.RiskClassification.NORMAL);
        assertThat(tx.getRiskScore()).isZero();
        assertThat(tx.getMerchantNormalized()).isEqualTo("coffee corner");
        assertThat(tx.getLocationNormalized()).isEqualTo("chennai");

        RiskAssessment assessment = riskAssessmentRepository.findByTransactionId(txId).orElseThrow();
        assertThat(assessment.getRiskScore()).isEqualTo((short) 0);
        assertThat(assessment.getRawScore()).isZero();
        assertThat(assessment.getClassification()).isEqualTo(RiskClassification.NORMAL);
        assertThat(assessment.getTriggeredRules()).isEmpty();
        assertThat(assessment.getExplanation())
                .contains("Risk score 0/100 (NORMAL); status APPROVED. No rules triggered.")
                .contains("rule-based indicator, not a probability of fraud");
        assertThat(assessment.getConfigSnapshot().rules()).isNotNull();
        assertThat(assessment.getConfigSnapshot().thresholds().suspiciousMin()).isEqualTo(30);
        assertThat(assessment.getConfigSnapshot().thresholds().highRiskMin()).isEqualTo(60);
        assertThat(assessment.getAssessedAt()).isEqualTo(tx.getTransactionTimestamp());

        // Role-specific detail checks (C4 vs D5)
        mockMvc.perform(get("/api/v1/customer/transactions/{id}", txId)
                        .header("Authorization", customerHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riskAssessment.rawScore").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.configSnapshot").doesNotExist());

        mockMvc.perform(get("/api/v1/admin/transactions/{id}", txId)
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerName").value("Ananya Rao"))
                .andExpect(jsonPath("$.riskAssessment.rawScore").value(0))
                .andExpect(jsonPath("$.riskAssessment.explanation").isString())
                .andExpect(jsonPath("$.riskAssessment.configSnapshot.thresholds.suspiciousMin").value(30));
    }

    @Test
    void suspiciousTransactionPersistsFlaggedStatusSuspiciousClassificationAndEvidence() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Rohan Kulkarni")
                .email("rohan.pipe@example.test")
                .registeredLocation("Hyderabad")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        // ₹60,000 in registered location triggers HIGH_VALUE (30) + UNUSUAL_SPENDING fallback (20) = 50 -> SUSPICIOUS / FLAGGED
        MvcResult createResult = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 60000.00,
                                  "merchantName": "Electronics Hub",
                                  "transactionType": "CARD",
                                  "location": "Hyderabad"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FLAGGED"))
                .andExpect(jsonPath("$.riskClassification").value("SUSPICIOUS"))
                .andExpect(jsonPath("$.riskScore").value(50))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules.length()").value(2))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].ruleCode").value("HIGH_VALUE"))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].reason").doesNotExist())
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].evidence").doesNotExist())
                .andReturn();

        UUID txId = UUID.fromString(OBJECT_MAPPER.readTree(createResult.getResponse().getContentAsString())
                .get("id").asString());

        RiskAssessment assessment = riskAssessmentRepository.findByTransactionId(txId).orElseThrow();
        assertThat(assessment.getRiskScore()).isEqualTo((short) 50);
        assertThat(assessment.getRawScore()).isEqualTo(50);
        assertThat(assessment.getClassification()).isEqualTo(RiskClassification.SUSPICIOUS);
        assertThat(assessment.getTriggeredRules()).hasSize(2);
        assertThat(assessment.getTriggeredRules().get(0).ruleCode()).isEqualTo("HIGH_VALUE");
        assertThat(assessment.getTriggeredRules().get(0).evidence().amount()).isEqualTo("60000.00");
        assertThat(assessment.getTriggeredRules().get(0).evidence().basis()).containsExactly("ABSOLUTE_LIMIT");
        assertThat(assessment.getTriggeredRules().get(1).ruleCode()).isEqualTo("UNUSUAL_SPENDING");
        assertThat(assessment.getTriggeredRules().get(1).evidence().basis()).containsExactly("FALLBACK");

        // Admin D5 exposes full reasons, evidence, explanation, and snapshot
        MvcResult adminResult = mockMvc.perform(get("/api/v1/admin/transactions/{id}", txId)
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FLAGGED"))
                .andExpect(jsonPath("$.riskClassification").value("SUSPICIOUS"))
                .andExpect(jsonPath("$.riskAssessment.rawScore").value(50))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].weight").value(30))
                .andExpect(jsonPath("$.riskAssessment.triggeredRules[0].reason").isNotEmpty())
                .andReturn();

        JsonNode adminRules = OBJECT_MAPPER.readTree(adminResult.getResponse().getContentAsString())
                .get("riskAssessment").get("triggeredRules");
        assertThat(new java.math.BigDecimal(adminRules.get(0).get("evidence").get("absoluteLimit").asString()))
                .isEqualByComparingTo("50000.00");
        assertThat(new java.math.BigDecimal(adminRules.get(1).get("evidence").get("fallbackThreshold").asString()))
                .isEqualByComparingTo("20000.00");
    }

    @Test
    void highRiskMultiRuleOverflowCapsScoreAt100AndPersistsBlockedStatus() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Deepak Iyer")
                .email("deepak.pipe@example.test")
                .registeredLocation("Chennai")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        // Temporarily raise HIGH_VALUE weight to 45 so all 5 rules sum to rawScore = 115 (> 100)
        jdbcTemplate.update("UPDATE fraud_rule_configurations SET weight = 45 WHERE rule_code = 'HIGH_VALUE'");
        try {
            String body = """
                    {
                      "amount": 75000.00,
                      "merchantName": "Jewel Palace",
                      "transactionType": "CARD",
                      "location": "Mumbai"
                    }
                    """;

            UUID finalTxId = null;
            for (int i = 0; i < 6; i++) {
                MvcResult res = mockMvc.perform(post("/api/v1/customer/transactions")
                                .header("Authorization", customerHeader)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andExpect(status().isCreated())
                        .andReturn();
                finalTxId = UUID.fromString(OBJECT_MAPPER.readTree(res.getResponse().getContentAsString())
                        .get("id").asString());
            }

            Transaction finalTx = transactionRepository.findById(finalTxId).orElseThrow();
            assertThat(finalTx.getStatus()).isEqualTo(TransactionStatus.BLOCKED);
            assertThat(finalTx.getRiskClassification())
                    .isEqualTo(com.frauddetection.transaction.domain.RiskClassification.HIGH_RISK);
            assertThat(finalTx.getRiskScore()).isEqualTo(100);

            RiskAssessment assessment = riskAssessmentRepository.findByTransactionId(finalTxId).orElseThrow();
            assertThat(assessment.getRiskScore()).isEqualTo((short) 100);
            assertThat(assessment.getRawScore()).isEqualTo(115);
            assertThat(assessment.getClassification()).isEqualTo(RiskClassification.HIGH_RISK);
            assertThat(assessment.getTriggeredRules()).hasSize(5);
            assertThat(assessment.getExplanation()).contains("(raw 115, capped at 100)");
            assertThat(assessment.getConfigSnapshot().rules().highValue().weight()).isEqualTo(45);
        } finally {
            jdbcTemplate.update("UPDATE fraud_rule_configurations SET weight = 30 WHERE rule_code = 'HIGH_VALUE'");
        }
    }

    @Test
    void persistedAssessmentIsImmutableAcrossSubsequentRuleConfigurationChanges() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Sneha Verma")
                .email("sneha.pipe@example.test")
                .registeredLocation("Pune")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        String payload = """
                {
                  "amount": 60000.00,
                  "merchantName": "Luxury Boutique",
                  "transactionType": "CARD",
                  "location": "Pune"
                }
                """;

        MvcResult firstRes = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.riskScore").value(50))
                .andExpect(jsonPath("$.status").value("FLAGGED"))
                .andReturn();
        UUID firstTxId = UUID.fromString(OBJECT_MAPPER.readTree(firstRes.getResponse().getContentAsString())
                .get("id").asString());

        // Mutate rule config and thresholds after the first transaction was assessed
        jdbcTemplate.update("""
                UPDATE fraud_rule_configurations
                SET weight = 50,
                    params = jsonb_set(params, '{absoluteLimit}', '80000.00'::jsonb)
                WHERE rule_code = 'HIGH_VALUE'
                """);
        jdbcTemplate.update("UPDATE risk_classification_config SET suspicious_min = 40 WHERE id = 1");

        try {
            // Re-reading the historical transaction via D5 must return the original immutable snapshot & score
            MvcResult historicalAdmin = mockMvc.perform(get("/api/v1/admin/transactions/{id}", firstTxId)
                            .header("Authorization", adminHeader))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode histNode = OBJECT_MAPPER.readTree(historicalAdmin.getResponse().getContentAsString());
            assertThat(histNode.get("riskScore").asInt()).isEqualTo(50);
            assertThat(histNode.get("status").asString()).isEqualTo("FLAGGED");
            assertThat(histNode.get("riskAssessment").get("rawScore").asInt()).isEqualTo(50);
            assertThat(histNode.get("riskAssessment").get("configSnapshot").get("rules").get("HIGH_VALUE").get("weight").asInt())
                    .isEqualTo(30);
            assertThat(histNode.get("riskAssessment").get("configSnapshot").get("thresholds").get("suspiciousMin").asInt())
                    .isEqualTo(30);

            // A new transaction of the same amount now evaluates against the updated config (HIGH_VALUE does not trigger)
            mockMvc.perform(post("/api/v1/customer/transactions")
                            .header("Authorization", customerHeader)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "amount": 60000.00,
                                      "merchantName": "Different Store",
                                      "transactionType": "CARD",
                                      "location": "Pune"
                                    }
                                    """))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.riskScore").value(20))
                    .andExpect(jsonPath("$.status").value("APPROVED"))
                    .andExpect(jsonPath("$.riskClassification").value("NORMAL"));
        } finally {
            jdbcTemplate.update("""
                    UPDATE fraud_rule_configurations
                    SET weight = 30,
                        params = jsonb_set(params, '{absoluteLimit}', '50000.00'::jsonb)
                    WHERE rule_code = 'HIGH_VALUE'
                    """);
            jdbcTemplate.update("UPDATE risk_classification_config SET suspicious_min = 30 WHERE id = 1");
        }
    }

    @Test
    void injectedFailureDuringAssessmentSaveRollsBackTransactionAndLeavesNoOrphanRows() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Karthik N")
                .email("karthik.rollback@example.test")
                .registeredLocation("Bengaluru")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        Mockito.doThrow(new RuntimeException("injected persistence failure"))
                .when(riskAssessmentRepository)
                .save(any());

        try {
            MvcResult failed = mockMvc.perform(post("/api/v1/customer/transactions")
                            .header("Authorization", customerHeader)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "amount": 1500.00,
                                      "merchantName": "Book Haven",
                                      "transactionType": "UPI",
                                      "location": "Bengaluru"
                                    }
                                    """))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                    .andReturn();

            assertThat(failed.getResponse().getContentAsString()).doesNotContain("injected persistence failure");
            assertThat(transactionRepository.count()).isZero();
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM risk_assessments", Integer.class)).isZero();
        } finally {
            Mockito.reset(riskAssessmentRepository);
        }
    }
}
