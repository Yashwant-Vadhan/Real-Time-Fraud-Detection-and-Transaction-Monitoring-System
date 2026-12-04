package com.frauddetection.simulation;

import com.frauddetection.auth.dto.RegisterRequest;
import com.frauddetection.auth.dto.RegisterResponse;
import com.frauddetection.auth.service.RegistrationService;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.service.TransactionProcessingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerSimulatorLimitsIT extends AbstractIntegrationTest {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private CustomerQueryService customerQueryService;

    @Autowired
    private TransactionProcessingService transactionProcessingService;

    @Test
    void returnsLimitsAndCountsOnlyNonManualTransactionsInSimulatedUsed() throws Exception {
        RegisterResponse user = registrationService.register(
                new RegisterRequest("Sim User", "sim.limits@example.com", "Secret123", "Chennai"));
        UUID customerId = customerQueryService.findCustomerIdByUserId(user.id()).orElseThrow();
        String token = jwtHelper.tokenForCustomer(user.id());

        transactionProcessingService.process(new ProcessTransactionCommand(
                customerId, new BigDecimal("100.00"), "Shop", TransactionType.UPI, "Chennai", TransactionSource.MANUAL));
        transactionProcessingService.process(new ProcessTransactionCommand(
                customerId, new BigDecimal("200.00"), "Shop", TransactionType.UPI, "Chennai", TransactionSource.AUTO_SIMULATION));
        transactionProcessingService.process(new ProcessTransactionCommand(
                customerId, new BigDecimal("300.00"), "Shop", TransactionType.CARD, "Chennai", TransactionSource.FRAUD_SCENARIO));

        mockMvc.perform(get("/api/v1/customer/simulator/limits")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxAutoCount").value(50))
                .andExpect(jsonPath("$.minIntervalSeconds").value(1))
                .andExpect(jsonPath("$.maxIntervalSeconds").value(60))
                .andExpect(jsonPath("$.defaultCount").value(10))
                .andExpect(jsonPath("$.defaultIntervalSeconds").value(5))
                .andExpect(jsonPath("$.maxScenarioTransactions").value(12))
                .andExpect(jsonPath("$.simulatedCap").value(1000))
                .andExpect(jsonPath("$.simulatedUsed").value(2));
    }
}
