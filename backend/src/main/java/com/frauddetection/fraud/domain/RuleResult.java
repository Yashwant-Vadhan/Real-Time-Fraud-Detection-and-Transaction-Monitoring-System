package com.frauddetection.fraud.domain;

import java.util.Map;
import java.util.Objects;

public record RuleResult(
        RuleCode code,
        boolean triggered,
        String reason,
        String customerSummary,
        Map<String, Object> evidence
) {
    public RuleResult {
        Objects.requireNonNull(code, "code must not be null");
        evidence = evidence == null ? Map.of() : Map.copyOf(evidence);
    }
}
