package com.frauddetection.fraud.domain;

import java.util.Map;
import java.util.Objects;

public record ConfigSnapshot(
        Map<RuleCode, RuleConfigEntry> rules,
        int suspiciousMin,
        int highRiskMin
) {
    public ConfigSnapshot {
        rules = rules == null ? Map.of() : Map.copyOf(rules);
    }

    public RuleConfigEntry rule(RuleCode code) {
        RuleConfigEntry entry = rules.get(code);
        if (entry == null) {
            throw new IllegalStateException("Missing rule configuration for " + code);
        }
        return entry;
    }

    public record RuleConfigEntry(
            RuleCode ruleCode,
            boolean enabled,
            int weight,
            Map<String, Object> params
    ) {
        public RuleConfigEntry {
            Objects.requireNonNull(ruleCode, "ruleCode must not be null");
            params = params == null ? Map.of() : Map.copyOf(params);
        }
    }
}
