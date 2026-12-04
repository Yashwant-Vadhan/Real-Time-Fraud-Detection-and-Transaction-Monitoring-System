package com.frauddetection.risk.domain;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record AssessmentConfigSnapshot(
        RuleSetSnapshot rules,
        ThresholdsSnapshot thresholds
) {
    public record RuleSetSnapshot(
            @JsonProperty("HIGH_VALUE") RuleConfigSnapshot highValue,
            @JsonProperty("REPEATED_TXN") RuleConfigSnapshot repeatedTxn,
            @JsonProperty("UNUSUAL_SPENDING") RuleConfigSnapshot unusualSpending,
            @JsonProperty("UNUSUAL_LOCATION") RuleConfigSnapshot unusualLocation,
            @JsonProperty("HIGH_FREQUENCY") RuleConfigSnapshot highFrequency
    ) {
    }

    public record RuleConfigSnapshot(
            boolean enabled,
            int weight,
            RuleParamsSnapshot params
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RuleParamsSnapshot(
            BigDecimal absoluteLimit,
            BigDecimal customerMaxFactor,
            Integer minHistoryCount,
            Integer historyWindowDays,
            Integer repeatCount,
            Integer windowSeconds,
            BigDecimal amountTolerancePercent,
            BigDecimal deviationMultiplier,
            Integer baselineWindowDays,
            Integer baselineMaxSamples,
            BigDecimal fallbackThreshold,
            Integer lookbackDays,
            Integer maxTransactions
    ) {
    }

    public record ThresholdsSnapshot(
            int suspiciousMin,
            int highRiskMin
    ) {
    }
}
