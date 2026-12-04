package com.frauddetection.simulation.controller;

import com.frauddetection.customer.service.CurrentCustomerProvider;
import com.frauddetection.simulation.dto.AutoSimulationStartRequest;
import com.frauddetection.simulation.dto.AutoSimulationStatusResponse;
import com.frauddetection.simulation.dto.SimulationLimitsResponse;
import com.frauddetection.simulation.service.AutoSimulationService;
import com.frauddetection.simulation.service.SimulationCapService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customer/simulator")
public class CustomerSimulatorController {

    private final CurrentCustomerProvider currentCustomerProvider;
    private final SimulationCapService simulationCapService;
    private final AutoSimulationService autoSimulationService;

    public CustomerSimulatorController(
            CurrentCustomerProvider currentCustomerProvider,
            SimulationCapService simulationCapService,
            AutoSimulationService autoSimulationService) {
        this.currentCustomerProvider = currentCustomerProvider;
        this.simulationCapService = simulationCapService;
        this.autoSimulationService = autoSimulationService;
    }

    @GetMapping("/limits")
    public SimulationLimitsResponse limits() {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        return simulationCapService.getLimits(customerId);
    }

    @PostMapping("/auto/start")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public AutoSimulationStatusResponse startAuto(
            @RequestBody(required = false) AutoSimulationStartRequest request) {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        Integer count = request != null ? request.count() : null;
        Integer intervalSeconds = request != null ? request.intervalSeconds() : null;
        return autoSimulationService.start(customerId, count, intervalSeconds);
    }

    @PostMapping("/auto/stop")
    public AutoSimulationStatusResponse stopAuto() {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        return autoSimulationService.stop(customerId);
    }

    @GetMapping("/auto/status")
    public AutoSimulationStatusResponse autoStatus() {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        return autoSimulationService.status(customerId);
    }
}
