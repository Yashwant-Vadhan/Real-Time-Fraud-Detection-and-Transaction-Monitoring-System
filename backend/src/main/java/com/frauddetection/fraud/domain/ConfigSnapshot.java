package com.frauddetection.fraud.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

public record ConfigSnapshot(
        Map<RuleCode, RuleConfigEntry> rules,
        Thresholds thresholds
) {
    public ConfigSnapshot {
        rules = rules == null ? Map.of() : Map.copyOf(new EnumMap<>(rules));
        Objects.requireNonNull(thresholds, "thresholds must not be null");
    }

    public ConfigSnapshot(Map<RuleCode, RuleConfigEntry> rules, int suspiciousMin, int highRiskMin) {
        this(rules, new Thresholds(suspiciousMin, highRiskMin));
    }

    @JsonIgnore
    public int suspiciousMin() {
        return thresholds.suspiciousMin();
    }

    @JsonIgnore
    public int highRiskMin() {
        return thresholds.highRiskMin();
    }

    public RuleConfigEntry rule(RuleCode code) {
        RuleConfigEntry entry = rules.get(code);
        if (entry == null) {
            throw new IllegalStateException("Missing rule configuration for " + code);
        }
        return entry;
    }

    public record RuleConfigEntry(
            @JsonIgnore RuleCode ruleCode,
            boolean enabled,
            int weight,
            Map<String, Object> params
    ) {
        public RuleConfigEntry {
            Objects.requireNonNull(ruleCode, "ruleCode must not be null");
            params = params == null ? Map.of() : Map.copyOf(params);
        }
    }

    public record Thresholds(
            int suspiciousMin,
            int highRiskMin
    ) {
    }
}
