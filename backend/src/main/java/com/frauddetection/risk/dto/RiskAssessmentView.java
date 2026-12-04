package com.frauddetection.risk.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RuleEvidenceSnapshot;

import java.time.Instant;
import java.util.List;

/**
 * Role-specific projection of an immutable persisted {@code RiskAssessment} (DESIGN §4.4, §10.2, FR-RSK-05).
 * <p>
 * Note: {@code riskScore} is a deterministic rule-based indicator (0..100), not a probability of fraud.
 * <ul>
 *   <li>Customer view: {@code {riskScore, classification, triggeredRules:[{ruleCode, ruleName, customerSummary}], assessedAt}}.
 *       Omits {@code rawScore}, {@code explanation}, {@code configSnapshot}, rule {@code weight}, {@code contribution},
 *       {@code reason}, and {@code evidence} (D-25).</li>
 *   <li>Admin view: includes all fields above plus {@code rawScore}, {@code explanation}, {@code configSnapshot},
 *       and per-rule {@code weight}, {@code contribution}, {@code reason}, and {@code evidence}.</li>
 * </ul>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RiskAssessmentView(
        int riskScore,
        Integer rawScore,
        String classification,
        String explanation,
        List<TriggeredRuleView> triggeredRules,
        Instant assessedAt,
        AssessmentConfigSnapshot configSnapshot
) {
    public RiskAssessmentView {
        triggeredRules = triggeredRules == null ? List.of() : List.copyOf(triggeredRules);
    }

    /**
     * Creates a customer-safe {@link RiskAssessmentView} omitting all admin-only fields.
     */
    public static RiskAssessmentView forCustomer(
            int riskScore,
            String classification,
            List<TriggeredRuleView> triggeredRules,
            Instant assessedAt) {
        return new RiskAssessmentView(
                riskScore,
                null,
                classification,
                null,
                triggeredRules,
                assessedAt,
                null);
    }

    /**
     * Creates a full admin {@link RiskAssessmentView} including raw score, explanation, evidence, and config snapshot.
     */
    public static RiskAssessmentView forAdmin(
            int riskScore,
            int rawScore,
            String classification,
            String explanation,
            List<TriggeredRuleView> triggeredRules,
            Instant assessedAt,
            AssessmentConfigSnapshot configSnapshot) {
        return new RiskAssessmentView(
                riskScore,
                rawScore,
                classification,
                explanation,
                triggeredRules,
                assessedAt,
                configSnapshot);
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TriggeredRuleView(
            String ruleCode,
            String ruleName,
            Integer weight,
            Integer contribution,
            String reason,
            String customerSummary,
            RuleEvidenceSnapshot evidence
    ) {
        /**
         * Creates a customer-safe triggered rule projection (omits weight, contribution, reason, and evidence).
         */
        public static TriggeredRuleView forCustomer(String ruleCode, String ruleName, String customerSummary) {
            return new TriggeredRuleView(ruleCode, ruleName, null, null, null, customerSummary, null);
        }

        /**
         * Creates a full admin triggered rule projection.
         */
        public static TriggeredRuleView forAdmin(
                String ruleCode,
                String ruleName,
                int weight,
                int contribution,
                String reason,
                String customerSummary,
                RuleEvidenceSnapshot evidence) {
            return new TriggeredRuleView(ruleCode, ruleName, weight, contribution, reason, customerSummary, evidence);
        }
    }
}
