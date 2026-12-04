package com.frauddetection.simulation.dto;

import java.time.Instant;

/**
 * Automatic simulation run status payload for C12-C14 (DESIGN §7.4, §10.4).
 */
public record AutoSimulationStatusResponse(
        AutoSimulationState state,
        int requested,
        int generated,
        int intervalSeconds,
        Instant startedAt,
        Instant finishedAt,
        String lastError
) {
    public static AutoSimulationStatusResponse idle() {
        return new AutoSimulationStatusResponse(AutoSimulationState.IDLE, 0, 0, 0, null, null, null);
    }
}
