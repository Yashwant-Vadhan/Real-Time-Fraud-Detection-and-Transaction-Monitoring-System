package com.frauddetection.transaction.controller;

import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.dto.TransactionResponse;
import com.frauddetection.transaction.service.AdminTransactionQueryService;
import com.frauddetection.transaction.service.TransactionPaginationHelper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/**
 * Admin transaction search and detail endpoints (DESIGN §10.5 D4 & D5).
 */
@RestController
@RequestMapping("/api/v1/admin/transactions")
public class AdminTransactionQueryController {

    private final AdminTransactionQueryService adminTransactionQueryService;

    public AdminTransactionQueryController(AdminTransactionQueryService adminTransactionQueryService) {
        this.adminTransactionQueryService = adminTransactionQueryService;
    }

    @GetMapping
    public PageResponse<TransactionResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) RiskClassification riskClassification,
            @RequestParam(required = false) TransactionType transactionType,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + TransactionPaginationHelper.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "transactionTimestamp,desc") String sort) {
        return adminTransactionQueryService.searchForAdmin(
                q, status, riskClassification, transactionType, customerId, from, to, page, size, sort);
    }

    @GetMapping("/{transactionId}")
    public TransactionDetailResponse detail(@PathVariable UUID transactionId) {
        return adminTransactionQueryService.getDetailForAdmin(transactionId);
    }
}
