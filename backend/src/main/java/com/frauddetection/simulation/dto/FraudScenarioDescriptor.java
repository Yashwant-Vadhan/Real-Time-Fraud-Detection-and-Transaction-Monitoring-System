package com.frauddetection.simulation.dto;

import java.util.List;

/**
 * Scenario catalog item returned by {@code GET /api/v1/customer/simulator/scenarios} (DESIGN §10.4 C15).
 */
public record FraudScenarioDescriptor(
        String code,
        String name,
        String description,
        List<String> expectedRules
) {
    public FraudScenarioDescriptor {
        expectedRules = expectedRules == null ? List.of() : List.copyOf(expectedRules);
    }
}
