package com.frauddetection.simulation.dto;

/**
 * Request payload for {@code POST /api/v1/customer/simulator/auto/start}.
 */
public record AutoSimulationStartRequest(
        Integer count,
        Integer intervalSeconds
) {
}
