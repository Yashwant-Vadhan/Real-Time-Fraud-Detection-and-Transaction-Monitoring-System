package com.frauddetection.fraud.dto;

import java.util.List;

public record RulesOverviewResponse(
        List<RuleConfigView> rules,
        ClassificationThresholdsView classificationThresholds,
        int weightSum,
        List<String> warnings
) {
}
