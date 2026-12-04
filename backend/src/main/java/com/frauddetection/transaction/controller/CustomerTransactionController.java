package com.frauddetection.transaction.controller;

import com.frauddetection.common.config.LocationsProperties;
import com.frauddetection.customer.service.CurrentCustomerProvider;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.dto.CreateTransactionRequest;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.service.TransactionProcessingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customer/transactions")
public class CustomerTransactionController {

    private final CurrentCustomerProvider currentCustomerProvider;
    private final TransactionProcessingService transactionProcessingService;
    private final LocationsProperties locationsProperties;

    public CustomerTransactionController(
            CurrentCustomerProvider currentCustomerProvider,
            TransactionProcessingService transactionProcessingService,
            LocationsProperties locationsProperties) {
        this.currentCustomerProvider = currentCustomerProvider;
        this.transactionProcessingService = transactionProcessingService;
        this.locationsProperties = locationsProperties;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionDetailResponse create(@Valid @RequestBody CreateTransactionRequest request) {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        String canonicalLocation = locationsProperties.findCanonical(request.location());
        String location = canonicalLocation != null ? canonicalLocation : request.location().trim();

        return transactionProcessingService.process(new ProcessTransactionCommand(
                customerId,
                request.amount(),
                request.merchantName(),
                request.transactionType(),
                location,
                TransactionSource.MANUAL));
    }
}
