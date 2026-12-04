package com.frauddetection.transaction.service;

import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerTransactionStatsPort;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.TransactionResponse;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Adapter implementing {@link CustomerTransactionStatsPort} inside {@code transaction}.
 */
@Component
public class JpaCustomerTransactionStatsAdapter implements CustomerTransactionStatsPort {

    private final TransactionQueryService transactionQueryService;

    public JpaCustomerTransactionStatsAdapter(TransactionQueryService transactionQueryService) {
        this.transactionQueryService = transactionQueryService;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Long> countByCustomerIds(Collection<UUID> customerIds) {
        return transactionQueryService.countByCustomerIds(customerIds);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerTransactionStats getCustomerStatistics(UUID customerId) {
        TransactionQueryService.CustomerTransactionStatsView view =
                transactionQueryService.getCustomerStatistics(customerId);
        return new CustomerTransactionStats(
                view.totalTransactions(),
                view.normalCount(),
                view.suspiciousCount(),
                view.highRiskCount(),
                view.approvedCount(),
                view.flaggedCount(),
                view.blockedCount(),
                view.totalApprovedAmount());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CustomerTransactionItem> listTransactions(
            UUID customerId,
            String status,
            String riskClassification,
            String transactionType,
            Instant from,
            Instant to,
            int page,
            int size,
            String sort) {
        PageResponse<TransactionResponse> result = transactionQueryService.listForCustomer(
                customerId,
                parseEnum(TransactionStatus.class, status, "status"),
                parseEnum(RiskClassification.class, riskClassification, "riskClassification"),
                parseEnum(TransactionType.class, transactionType, "transactionType"),
                from,
                to,
                page,
                size,
                sort);
        List<CustomerTransactionItem> items = result.content().stream()
                .map(tx -> new CustomerTransactionItem(
                        tx.id(),
                        tx.customerId(),
                        tx.amount(),
                        tx.currency(),
                        tx.merchantName(),
                        tx.transactionType().name(),
                        tx.location(),
                        tx.transactionTimestamp(),
                        tx.status().name(),
                        tx.riskScore(),
                        tx.riskClassification().name(),
                        tx.source().name()))
                .toList();
        return new PageResponse<>(items, result.page(), result.size(), result.totalElements(), result.totalPages());
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, String fieldName) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Invalid value '" + value + "' for parameter '" + fieldName + "'.");
        }
    }
}
