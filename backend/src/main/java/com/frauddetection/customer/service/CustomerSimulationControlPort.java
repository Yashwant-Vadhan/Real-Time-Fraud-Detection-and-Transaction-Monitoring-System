package com.frauddetection.customer.service;

import java.util.UUID;

/**
 * Port for stopping an active automatic simulation when a customer account is disabled.
 */
public interface CustomerSimulationControlPort {

    /**
     * Stops any currently running automatic simulation for {@code customerId}.
     */
    void stopIfRunning(UUID customerId);
}
