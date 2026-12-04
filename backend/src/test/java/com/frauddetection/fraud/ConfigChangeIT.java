package com.frauddetection.fraud;

import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.TriggeredRuleSnapshot;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests proving configuration changes apply to the next transaction only,
 * the stored snapshot equals the configuration used, disabled rules never score,
 * and earlier assessments remain byte-identical (T3-022).
 */
class ConfigChangeIT extends AbstractIntegrationTest {

    private final JsonParser jsonParser = JsonParserFactory.getJsonParser();

    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;

    @Autowired
    private DataSource dataSource;

    @Test
    void configChangesApplyToNextTransactionOnlyAndLeaveEarlierAssessmentsByteIdentical() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Meera Iyer")
                .email("meera.configchange@example.test")
                .registeredLocation("Chennai")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        // TX1 under default seeded config:
        // UNUSUAL_SPENDING (weight 15, fallbackThreshold 25000) + UNUSUAL_LOCATION (weight 20) => score 35, SUSPICIOUS, FLAGGED
        String tx1Payload = """
                {
                  "amount": 30000.00,
                  "merchantName": "Luxury Electronics",
                  "transactionType": "CARD",
                  "location": "Mumbai"
                }
                """;

        MvcResult tx1Result = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tx1Payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FLAGGED"))
                .andExpect(jsonPath("$.riskAssessment.riskScore").value(35))
                .andExpect(jsonPath("$.riskAssessment.classification").value("SUSPICIOUS"))
                .andReturn();

        UUID tx1Id = UUID.fromString((String) jsonParser.parseMap(tx1Result.getResponse().getContentAsString()).get("id"));

        RiskAssessment tx1Before = riskAssessmentRepository.findByTransactionId(tx1Id).orElseThrow();
        assertThat(tx1Before.getRiskScore()).isEqualTo((short) 35);
        assertThat(tx1Before.getRawScore()).isEqualTo(35);
        assertThat(tx1Before.getClassification()).isEqualTo(RiskClassification.SUSPICIOUS);
        assertThat(tx1Before.getTriggeredRules())
                .extracting(TriggeredRuleSnapshot::ruleCode)
                .containsExactlyInAnyOrder(RuleCode.UNUSUAL_SPENDING.name(), RuleCode.UNUSUAL_LOCATION.name());
        assertThat(tx1Before.getConfigSnapshot().thresholds().suspiciousMin()).isEqualTo(30);
        assertThat(tx1Before.getConfigSnapshot().thresholds().highRiskMin()).isEqualTo(60);
        assertThat(tx1Before.getConfigSnapshot().rules().unusualSpending().weight()).isEqualTo(20);
        assertThat(tx1Before.getConfigSnapshot().rules().unusualLocation().enabled()).isTrue();

        AssessmentDbRecord tx1RawBefore = readRawAssessmentRecord(tx1Id);
        String tx1AdminJsonBefore = mockMvc.perform(get("/api/v1/admin/transactions/{id}", tx1Id)
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Update 1: Disable UNUSUAL_LOCATION through Admin API
        mockMvc.perform(put("/api/v1/admin/rules/UNUSUAL_LOCATION")
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "enabled": false,
                                  "weight": 20,
                                  "params": { "lookbackDays": 180 },
                                  "version": 0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rule.enabled").value(false))
                .andExpect(jsonPath("$.rule.version").value(1));

        // Update 2: Increase UNUSUAL_SPENDING weight from 20 -> 45
        mockMvc.perform(put("/api/v1/admin/rules/UNUSUAL_SPENDING")
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "enabled": true,
                                  "weight": 45,
                                  "params": {
                                    "deviationMultiplier": 2.5,
                                    "minHistoryCount": 3,
                                    "baselineWindowDays": 90,
                                    "baselineMaxSamples": 100,
                                    "fallbackThreshold": 25000
                                  },
                                  "version": 0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rule.weight").value(45))
                .andExpect(jsonPath("$.rule.version").value(1));

        // Update 3: Lower highRiskMin from 60 -> 45 (and suspiciousMin 30 -> 35)
        mockMvc.perform(put("/api/v1/admin/classification-thresholds")
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "suspiciousMin": 35,
                                  "highRiskMin": 45,
                                  "version": 0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suspiciousMin").value(35))
                .andExpect(jsonPath("$.highRiskMin").value(45));

        // Earlier assessment TX1 must be byte-identical immediately after config changes
        assertThat(readRawAssessmentRecord(tx1Id)).isEqualTo(tx1RawBefore);
        String tx1AdminJsonAfterConfig = mockMvc.perform(get("/api/v1/admin/transactions/{id}", tx1Id)
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(tx1AdminJsonAfterConfig).isEqualTo(tx1AdminJsonBefore);

        // TX2 under updated config:
        // Unusual location (Delhi) is disabled -> must NOT score
        // UNUSUAL_SPENDING triggers with new weight 45 -> score 45, HIGH_RISK (>= 45), BLOCKED
        String tx2Payload = """
                {
                  "amount": 32000.00,
                  "merchantName": "Premium Jewellers",
                  "transactionType": "UPI",
                  "location": "Delhi"
                }
                """;

        MvcResult tx2Result = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tx2Payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("BLOCKED"))
                .andExpect(jsonPath("$.riskAssessment.riskScore").value(45))
                .andExpect(jsonPath("$.riskAssessment.classification").value("HIGH_RISK"))
                .andReturn();

        UUID tx2Id = UUID.fromString((String) jsonParser.parseMap(tx2Result.getResponse().getContentAsString()).get("id"));
        RiskAssessment tx2Assessment = riskAssessmentRepository.findByTransactionId(tx2Id).orElseThrow();

        assertThat(tx2Assessment.getRiskScore()).isEqualTo((short) 45);
        assertThat(tx2Assessment.getRawScore()).isEqualTo(45);
        assertThat(tx2Assessment.getClassification()).isEqualTo(RiskClassification.HIGH_RISK);
        assertThat(tx2Assessment.getTriggeredRules())
                .extracting(TriggeredRuleSnapshot::ruleCode)
                .containsExactly(RuleCode.UNUSUAL_SPENDING.name());
        assertThat(tx2Assessment.getTriggeredRules().getFirst().weight()).isEqualTo(45);

        // Stored snapshot equals the updated configuration used
        assertThat(tx2Assessment.getConfigSnapshot().thresholds().suspiciousMin()).isEqualTo(35);
        assertThat(tx2Assessment.getConfigSnapshot().thresholds().highRiskMin()).isEqualTo(45);
        assertThat(tx2Assessment.getConfigSnapshot().rules().unusualSpending().weight()).isEqualTo(45);
        assertThat(tx2Assessment.getConfigSnapshot().rules().unusualLocation().enabled()).isFalse();

        // Earlier assessment TX1 remains byte-identical even after TX2 is processed
        assertThat(readRawAssessmentRecord(tx1Id)).isEqualTo(tx1RawBefore);
    }

    private AssessmentDbRecord readRawAssessmentRecord(UUID transactionId) throws Exception {
        String sql = """
                SELECT risk_score, raw_score, classification, triggered_rules::text, explanation, config_snapshot::text, assessed_at::text
                FROM risk_assessments
                WHERE transaction_id = ?
                """;
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, transactionId);
            try (ResultSet rs = ps.executeQuery()) {
                assertThat(rs.next()).isTrue();
                return new AssessmentDbRecord(
                        rs.getShort(1),
                        rs.getInt(2),
                        rs.getString(3),
                        rs.getString(4),
                        rs.getString(5),
                        rs.getString(6),
                        rs.getString(7));
            }
        }
    }

    private record AssessmentDbRecord(
            short riskScore,
            int rawScore,
            String classification,
            String triggeredRulesJson,
            String explanation,
            String configSnapshotJson,
            String assessedAt) {
    }
}
