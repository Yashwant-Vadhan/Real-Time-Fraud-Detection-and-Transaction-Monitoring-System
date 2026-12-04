package com.frauddetection.customer.controller;

import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.customer.dto.AdminCustomerDetailResponse;
import com.frauddetection.customer.dto.AdminCustomerListItem;
import com.frauddetection.customer.service.AdminCustomerQueryService;
import com.frauddetection.customer.service.CustomerTransactionStatsPort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

/**
 * Admin customer directory, detail statistics, and customer transaction endpoints (DESIGN §10.5 D12–D14).
 */
@RestController
@RequestMapping("/api/v1/admin/customers")
public class AdminCustomerController {

    private final AdminCustomerQueryService adminCustomerQueryService;

    public AdminCustomerController(AdminCustomerQueryService adminCustomerQueryService) {
        this.adminCustomerQueryService = adminCustomerQueryService;
    }

    @GetMapping
    public PageResponse<AdminCustomerListItem> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + AdminCustomerQueryService.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {
        return adminCustomerQueryService.listForAdmin(q, enabled, page, size, sort);
    }

    @GetMapping("/{customerId}")
    public AdminCustomerDetailResponse detail(@PathVariable UUID customerId) {
        return adminCustomerQueryService.getDetailForAdmin(customerId);
    }

    @GetMapping("/{customerId}/transactions")
    public PageResponse<CustomerTransactionStatsPort.CustomerTransactionItem> transactions(
            @PathVariable UUID customerId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String riskClassification,
            @RequestParam(required = false) String transactionType,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + AdminCustomerQueryService.DEFAULT_SIZE) int size,
            @RequestParam(defaultValue = "transactionTimestamp,desc") String sort) {
        return adminCustomerQueryService.listTransactionsForAdmin(
                customerId, status, riskClassification, transactionType, from, to, page, size, sort);
    }
}
