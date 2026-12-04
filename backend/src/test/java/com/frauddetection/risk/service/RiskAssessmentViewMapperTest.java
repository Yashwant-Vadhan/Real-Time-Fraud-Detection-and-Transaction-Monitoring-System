package com.frauddetection.risk.service;

import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.RuleEvidenceSnapshot;
import com.frauddetection.risk.domain.TriggeredRuleSnapshot;
import com.frauddetection.risk.dto.RiskAssessmentView;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RiskAssessmentViewMapperTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Instant ASSESSED_AT = Instant.parse("2026-12-04T09:15:30Z");

    private final RiskAssessmentViewMapper mapper = new RiskAssessmentViewMapper();

    @Test
    void customerViewSerializedJsonContainsOnlyAllowedFieldsAndOmitsAdminOnlyData() throws Exception {
        RiskAssessment assessment = sampleAssessment();

        RiskAssessmentView customerView = mapper.toCustomerView(assessment);
        String json = OBJECT_MAPPER.writeValueAsString(customerView);
        JsonNode root = OBJECT_MAPPER.readTree(json);

        assertThat(root.get("riskScore").asInt()).isEqualTo(75);
        assertThat(root.get("classification").asText()).isEqualTo("HIGH_RISK");
        assertThat(root.get("assessedAt").asText()).isEqualTo(ASSESSED_AT.toString());

        // Strictly omitted admin-only top-level fields (DESIGN §4.4, §10.2, D-25)
        assertThat(root.has("rawScore")).isFalse();
        assertThat(root.has("explanation")).isFalse();
        assertThat(root.has("configSnapshot")).isFalse();

        JsonNode rules = root.get("triggeredRules");
        assertThat(rules).hasSize(2);
        JsonNode firstRule = rules.get(0);
        assertThat(firstRule.get("ruleCode").asText()).isEqualTo("HIGH_VALUE");
        assertThat(firstRule.get("ruleName").asText()).isEqualTo("High-value transaction");
        assertThat(firstRule.get("customerSummary").asText()).isEqualTo("This amount is unusually high.");

        // Strictly omitted admin-only per-rule fields
        assertThat(firstRule.has("weight")).isFalse();
        assertThat(firstRule.has("contribution")).isFalse();
        assertThat(firstRule.has("reason")).isFalse();
        assertThat(firstRule.has("evidence")).isFalse();

        // Double check raw JSON string does not leak thresholds or reasons
        assertThat(json).doesNotContain("rawScore");
        assertThat(json).doesNotContain("configSnapshot");
        assertThat(json).doesNotContain("evidence");
        assertThat(json).doesNotContain("50000.00");
        assertThat(json).doesNotContain("ABSOLUTE_LIMIT");
    }

    @Test
    void adminViewSerializedJsonContainsAllAdminFieldsAndIndicatorNote() throws Exception {
        RiskAssessment assessment = sampleAssessment();

        RiskAssessmentView adminView = mapper.toAdminView(assessment);
        String json = OBJECT_MAPPER.writeValueAsString(adminView);
        JsonNode root = OBJECT_MAPPER.readTree(json);

        assertThat(root.get("riskScore").asInt()).isEqualTo(75);
        assertThat(root.get("rawScore").asInt()).isEqualTo(75);
        assertThat(root.get("classification").asText()).isEqualTo("HIGH_RISK");
        assertThat(root.get("explanation").asText()).contains("rule-based indicator, not a probability of fraud");
        assertThat(root.get("assessedAt").asText()).isEqualTo(ASSESSED_AT.toString());

        JsonNode configSnapshot = root.get("configSnapshot");
        assertThat(configSnapshot.get("thresholds").get("suspiciousMin").asInt()).isEqualTo(30);
        assertThat(configSnapshot.get("thresholds").get("highRiskMin").asInt()).isEqualTo(60);
        assertThat(configSnapshot.get("rules").get("HIGH_VALUE").get("weight").asInt()).isEqualTo(30);

        JsonNode firstRule = root.get("triggeredRules").get(0);
        assertThat(firstRule.get("ruleCode").asText()).isEqualTo("HIGH_VALUE");
        assertThat(firstRule.get("ruleName").asText()).isEqualTo("High-value transaction");
        assertThat(firstRule.get("weight").asInt()).isEqualTo(30);
        assertThat(firstRule.get("contribution").asInt()).isEqualTo(30);
        assertThat(firstRule.get("reason").asText()).contains("₹75,000.00");
        assertThat(firstRule.get("customerSummary").asText()).isEqualTo("This amount is unusually high.");
        assertThat(firstRule.get("evidence").get("amount").asText()).isEqualTo("75000.00");
        assertThat(firstRule.get("evidence").get("absoluteLimit").asText()).isEqualTo("50000.00");
        assertThat(firstRule.get("evidence").get("basis").get(0).asText()).isEqualTo("ABSOLUTE_LIMIT");
    }

    private static RiskAssessment sampleAssessment() {
        RuleEvidenceSnapshot hvEvidence = new RuleEvidenceSnapshot(
                "75000.00", "50000.00", List.of("ABSOLUTE_LIMIT"), null, 0,
                null, null, null, null, null, null, null, null, null, null, null);
        RuleEvidenceSnapshot locEvidence = new RuleEvidenceSnapshot(
                null, null, null, null, null,
                null, null, null, null, null, null,
                "Dubai", List.of("chennai"), 90, null, null);

        List<TriggeredRuleSnapshot> rules = List.of(
                new TriggeredRuleSnapshot(
                        "HIGH_VALUE",
                        "High-value transaction",
                        30,
                        30,
                        "Amount ₹75,000.00 exceeds the absolute limit ₹50,000.00.",
                        "This amount is unusually high.",
                        hvEvidence),
                new TriggeredRuleSnapshot(
                        "UNUSUAL_LOCATION",
                        "Unusual location",
                        25,
                        25,
                        "Transaction location 'Dubai' is not in the customer's registered or recently approved locations.",
                        "This payment came from a location you haven't used before.",
                        locEvidence));

        AssessmentConfigSnapshot.RuleConfigSnapshot hvConfig = new AssessmentConfigSnapshot.RuleConfigSnapshot(
                true,
                30,
                new AssessmentConfigSnapshot.RuleParamsSnapshot(
                        new BigDecimal("50000.00"), new BigDecimal("3.0"), 3, 90,
                        null, null, null, null, null, null, null, null, null));
        AssessmentConfigSnapshot snapshot = new AssessmentConfigSnapshot(
                new AssessmentConfigSnapshot.RuleSetSnapshot(hvConfig, null, null, null, null),
                new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60));

        return new RiskAssessment(
                UUID.randomUUID(),
                UUID.randomUUID(),
                (short) 75,
                75,
                RiskClassification.HIGH_RISK,
                rules,
                "Risk score 75/100 (HIGH_RISK); status BLOCKED. Triggered rules: High-value transaction (+30): ... | "
                        + ExplanationBuilder.INDICATOR_NOTE,
                snapshot,
                ASSESSED_AT);
    }
}
