package com.frauddetection.simulation.dto;

import com.frauddetection.transaction.dto.TransactionResponse;

import java.util.List;

/**
 * Result of executing a fraud scenario via {@code POST /api/v1/customer/simulator/scenarios/{scenarioCode}/run}
 * (DESIGN §7.5, §10.4 C16).
 */
public record FraudScenarioRunResponse(
        String scenarioCode,
        List<TransactionResponse> transactions,
        List<String> expectedRules,
        List<String> triggeredRules,
        boolean expectedRulesTriggered,
        String notes
) {
    public FraudScenarioRunResponse {
        transactions = transactions == null ? List.of() : List.copyOf(transactions);
        expectedRules = expectedRules == null ? List.of() : List.copyOf(expectedRules);
        triggeredRules = triggeredRules == null ? List.of() : List.copyOf(triggeredRules);
    }
}
