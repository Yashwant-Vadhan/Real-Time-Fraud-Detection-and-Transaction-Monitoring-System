package com.frauddetection.risk.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RuleEvidenceSnapshot;

import java.time.Instant;
import java.util.List;

/**
 * Customer or admin projection of a persisted {@code RiskAssessment} (DESIGN §4.4, §10.2).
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
    }
}
