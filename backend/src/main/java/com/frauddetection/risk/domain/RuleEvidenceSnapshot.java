package com.frauddetection.risk.domain;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RuleEvidenceSnapshot(
        String amount,
        String absoluteLimit,
        List<String> basis,
        String customerMax,
        Integer historyCount,
        Integer repeatCount,
        Integer windowSeconds,
        String amountTolerancePercent,
        String baselineMedian,
        String deviationMultiplier,
        String fallbackThreshold,
        String location,
        List<String> knownLocations,
        Integer lookbackDays,
        Integer observedCount,
        Integer maxTransactions
) {
    public RuleEvidenceSnapshot {
        basis = basis == null ? null : List.copyOf(basis);
        knownLocations = knownLocations == null ? null : List.copyOf(knownLocations);
    }
}
