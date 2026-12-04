package com.frauddetection.risk.domain;

public record TriggeredRuleSnapshot(
        String ruleCode,
        String ruleName,
        int weight,
        int contribution,
        String reason,
        String customerSummary,
        RuleEvidenceSnapshot evidence
) {
}
