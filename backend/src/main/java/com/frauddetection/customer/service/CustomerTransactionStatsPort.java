package com.frauddetection.customer.service;

import com.frauddetection.common.dto.PageResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Port declared by {@code customer} and implemented by {@code transaction} to keep {@code customer}
 * free of direct dependencies on {@code transaction} (TECH_RULES §3.2 rule 9).
 */
public interface CustomerTransactionStatsPort {

    /** Batch-counts transactions per customer id. */
    Map<UUID, Long> countByCustomerIds(Collection<UUID> customerIds);

    /** Returns aggregated transaction statistics for a single customer. */
    CustomerTransactionStats getCustomerStatistics(UUID customerId);

    /** Lists customer transactions with optional filters matching C3/D14. */
    PageResponse<CustomerTransactionItem> listTransactions(
            UUID customerId,
            String status,
            String riskClassification,
            String transactionType,
            Instant from,
            Instant to,
            int page,
            int size,
            String sort);

    record CustomerTransactionStats(
            long totalTransactions,
            long normalCount,
            long suspiciousCount,
            long highRiskCount,
            long approvedCount,
            long flaggedCount,
            long blockedCount,
            BigDecimal totalApprovedAmount
    ) {
    }

    record CustomerTransactionItem(
            UUID id,
            UUID customerId,
            BigDecimal amount,
            String currency,
            String merchantName,
            String transactionType,
            String location,
            Instant transactionTimestamp,
            String status,
            int riskScore,
            String riskClassification,
            String source
    ) {
    }
}
