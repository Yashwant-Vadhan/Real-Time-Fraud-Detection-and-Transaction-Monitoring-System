package com.frauddetection.simulation.service;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.simulation.dto.SimulationLimitsResponse;
import com.frauddetection.transaction.service.TransactionQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Enforces per-customer simulation caps and builds {@link SimulationLimitsResponse}.
 */
@Service
public class SimulationCapService {

    private final SimulationProperties properties;
    private final TransactionQueryService transactionQueryService;

    public SimulationCapService(
            SimulationProperties properties,
            TransactionQueryService transactionQueryService) {
        this.properties = properties;
        this.transactionQueryService = transactionQueryService;
    }

    /**
     * Returns configured simulation limits along with the customer's non-MANUAL count.
     */
    @Transactional(readOnly = true)
    public SimulationLimitsResponse getLimits(UUID customerId) {
        long used = transactionQueryService.countSimulatedByCustomerId(customerId);
        return new SimulationLimitsResponse(
                properties.getMaxAutoCount(),
                properties.getMinIntervalSeconds(),
                properties.getMaxIntervalSeconds(),
                properties.getDefaultCount(),
                properties.getDefaultIntervalSeconds(),
                properties.getMaxScenarioTransactions(),
                properties.getMaxSimulatedPerCustomer(),
                used);
    }

    /**
     * Returns remaining simulated transactions allowed for {@code customerId}.
     */
    @Transactional(readOnly = true)
    public long remainingCapacity(UUID customerId) {
        long used = transactionQueryService.countSimulatedByCustomerId(customerId);
        return Math.max(0L, properties.getMaxSimulatedPerCustomer() - used);
    }

    /**
     * Ensures {@code customerId} has capacity for {@code requestedCount} additional simulated transactions.
     */
    @Transactional(readOnly = true)
    public void ensureCapacityAvailable(UUID customerId, int requestedCount) {
        long used = transactionQueryService.countSimulatedByCustomerId(customerId);
        long cap = properties.getMaxSimulatedPerCustomer();
        if (used >= cap || used + requestedCount > cap) {
            throw new ApiException(
                    ErrorCode.SIMULATION_CAP_REACHED,
                    "Customer simulated transaction cap (" + cap + ") reached or would be exceeded.");
        }
    }
}
