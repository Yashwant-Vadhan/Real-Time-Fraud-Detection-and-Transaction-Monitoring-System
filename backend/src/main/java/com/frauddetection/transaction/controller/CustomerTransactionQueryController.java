package com.frauddetection.transaction.controller;

import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.customer.service.CurrentCustomerProvider;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.dto.TransactionResponse;
import com.frauddetection.transaction.service.TransactionPaginationHelper;
import com.frauddetection.transaction.service.TransactionQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/**
 * Customer transaction listing and detail endpoints (DESIGN §10.4 C3 & C4).
 */
@RestController
@RequestMapping("/api/v1/customer/transactions")
public class CustomerTransactionQueryController {

    private final CurrentCustomerProvider currentCustomerProvider;
    private final TransactionQueryService transactionQueryService;

    public CustomerTransactionQueryController(
            CurrentCustomerProvider currentCustomerProvider,
            TransactionQueryService transactionQueryService) {
        this.currentCustomerProvider = currentCustomerProvider;
        this.transactionQueryService = transactionQueryService;
    }

    @GetMapping
    public PageResponse<TransactionResponse> list(
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) RiskClassification riskClassification,
            @RequestParam(required = false) TransactionType transactionType,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + TransactionPaginationHelper.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "transactionTimestamp,desc") String sort) {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        return transactionQueryService.listForCustomer(
                customerId, status, riskClassification, transactionType, from, to, page, size, sort);
    }

    @GetMapping("/{transactionId}")
    public TransactionDetailResponse detail(@PathVariable UUID transactionId) {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        return transactionQueryService.getDetailForCustomer(customerId, transactionId);
    }
}
