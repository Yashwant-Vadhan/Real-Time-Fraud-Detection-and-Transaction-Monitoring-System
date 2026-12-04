package com.frauddetection.simulation.controller;

import com.frauddetection.customer.service.CurrentCustomerProvider;
import com.frauddetection.simulation.dto.SimulationLimitsResponse;
import com.frauddetection.simulation.service.SimulationCapService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customer/simulator")
public class CustomerSimulatorController {

    private final CurrentCustomerProvider currentCustomerProvider;
    private final SimulationCapService simulationCapService;

    public CustomerSimulatorController(
            CurrentCustomerProvider currentCustomerProvider,
            SimulationCapService simulationCapService) {
        this.currentCustomerProvider = currentCustomerProvider;
        this.simulationCapService = simulationCapService;
    }

    @GetMapping("/limits")
    public SimulationLimitsResponse limits() {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        return simulationCapService.getLimits(customerId);
    }
}
