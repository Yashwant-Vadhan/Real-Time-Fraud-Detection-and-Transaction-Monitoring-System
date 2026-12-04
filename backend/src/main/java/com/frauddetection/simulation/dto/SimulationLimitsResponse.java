package com.frauddetection.simulation.dto;

/**
 * Simulator limits and per-customer cap usage payload for {@code GET /api/v1/customer/simulator/limits}.
 */
public record SimulationLimitsResponse(
        int maxAutoCount,
        int minIntervalSeconds,
        int maxIntervalSeconds,
        int defaultCount,
        int defaultIntervalSeconds,
        int maxScenarioTransactions,
        long simulatedCap,
        long simulatedUsed
) {
}
