package com.frauddetection.transaction.service;

import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.service.RiskAssessmentQueryService;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.dto.TransactionResponse;
import com.frauddetection.transaction.repository.TransactionRepository;
import com.frauddetection.transaction.repository.TransactionSpecifications;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Customer-scoped read-only transaction query service (DESIGN §10.4 C3 & C4).
 */
@Service
public class TransactionQueryService {

    private final TransactionRepository transactionRepository;
    private final RiskAssessmentQueryService riskAssessmentQueryService;
    private final AlertQueryService alertQueryService;

    public TransactionQueryService(
            TransactionRepository transactionRepository,
            RiskAssessmentQueryService riskAssessmentQueryService,
            AlertQueryService alertQueryService) {
        this.transactionRepository = transactionRepository;
        this.riskAssessmentQueryService = riskAssessmentQueryService;
        this.alertQueryService = alertQueryService;
    }

    /**
     * Lists transactions belonging strictly to {@code customerId} with optional filters,
     * validated pagination (max 100), and whitelisted sorting.
     */
    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> listForCustomer(
            UUID customerId,
            TransactionStatus status,
            RiskClassification riskClassification,
            TransactionType transactionType,
            Instant from,
            Instant to,
            int page,
            int size,
            String sort) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "'from' timestamp must not be after 'to'.");
        }
        Pageable pageable = TransactionPaginationHelper.toPageable(page, size, sort);
        Specification<Transaction> spec = TransactionSpecifications.forCustomer(
                customerId, status, riskClassification, transactionType, from, to);
        Page<TransactionResponse> result = transactionRepository.findAll(spec, pageable)
                .map(TransactionResponse::forCustomer);
        return PageResponse.from(result);
    }

    /**
     * Returns customer-safe detail for a transaction owned by {@code customerId};
     * missing or foreign transaction IDs throw 404 {@code NOT_FOUND}.
     */
    @Transactional(readOnly = true)
    public TransactionDetailResponse getDetailForCustomer(UUID customerId, UUID transactionId) {
        Transaction tx = transactionRepository.findByIdAndCustomerId(transactionId, customerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Transaction not found."));
        RiskAssessmentView assessmentView = riskAssessmentQueryService
                .findCustomerViewByTransactionId(tx.getId())
                .orElse(null);
        UUID alertId = alertQueryService.findByTransactionId(tx.getId())
                .map(AlertSummaryView::id)
                .orElse(null);
        return TransactionDetailResponse.forCustomer(tx, assessmentView, alertId);
    }

    /**
     * Counts non-{@code MANUAL} (simulated) transactions created for {@code customerId}.
     */
    @Transactional(readOnly = true)
    public long countSimulatedByCustomerId(UUID customerId) {
        return transactionRepository.countByCustomerIdAndSourceNot(customerId, TransactionSource.MANUAL);
    }

    /**
     * Read-only transaction summary for customer alert views.
     */
    public record CustomerTransactionSummaryView(
            UUID id,
            BigDecimal amount,
            String merchantName,
            Instant transactionTimestamp,
            TransactionStatus status) {
    }

    /**
     * Batch-loads customer-owned transaction summaries keyed by transaction ID.
     */
    @Transactional(readOnly = true)
    public Map<UUID, CustomerTransactionSummaryView> findCustomerSummariesByIds(
            UUID customerId,
            Collection<UUID> transactionIds) {
        if (transactionIds == null || transactionIds.isEmpty()) {
            return Map.of();
        }
        return transactionRepository.findByCustomerIdAndIdIn(customerId, transactionIds).stream()
                .map(tx -> new CustomerTransactionSummaryView(
                        tx.getId(),
                        tx.getAmount(),
                        tx.getMerchantName(),
                        tx.getTransactionTimestamp(),
                        tx.getStatus()))
                .collect(Collectors.toMap(CustomerTransactionSummaryView::id, Function.identity()));
    }

    /**
     * Batch-counts total transactions per customer id (TECH_RULES §3.2 rule 8).
     */
    @Transactional(readOnly = true)
    public Map<UUID, Long> countByCustomerIds(Collection<UUID> customerIds) {
        if (customerIds == null || customerIds.isEmpty()) {
            return Map.of();
        }
        return transactionRepository.countByCustomerIdInGroupByCustomerId(customerIds).stream()
                .collect(Collectors.toMap(
                        TransactionRepository.CustomerCountProjection::getCustomerId,
                        TransactionRepository.CustomerCountProjection::getCount));
    }

    /**
     * Aggregated transaction statistics for a single customer (DESIGN §10.5 D13).
     */
    public record CustomerTransactionStatsView(
            long totalTransactions,
            long normalCount,
            long suspiciousCount,
            long highRiskCount,
            long approvedCount,
            long flaggedCount,
            long blockedCount,
            BigDecimal totalApprovedAmount) {
    }

    /**
     * Computes aggregated transaction statistics by classification, status, and approved total for {@code customerId}.
     */
    @Transactional(readOnly = true)
    public CustomerTransactionStatsView getCustomerStatistics(UUID customerId) {
        long normal = 0;
        long suspicious = 0;
        long highRisk = 0;
        for (TransactionRepository.ClassificationCountProjection row :
                transactionRepository.countByRiskClassificationForCustomer(customerId)) {
            switch (row.getClassification()) {
                case NORMAL -> normal = row.getCount();
                case SUSPICIOUS -> suspicious = row.getCount();
                case HIGH_RISK -> highRisk = row.getCount();
            }
        }

        long approved = 0;
        long flagged = 0;
        long blocked = 0;
        for (TransactionRepository.StatusCountProjection row :
                transactionRepository.countByStatusForCustomer(customerId)) {
            switch (row.getStatus()) {
                case APPROVED -> approved = row.getCount();
                case FLAGGED -> flagged = row.getCount();
                case BLOCKED -> blocked = row.getCount();
            }
        }

        BigDecimal totalApprovedAmount = transactionRepository.sumAmountByCustomerIdAndStatus(
                customerId, TransactionStatus.APPROVED);
        if (totalApprovedAmount == null) {
            totalApprovedAmount = BigDecimal.ZERO;
        }
        totalApprovedAmount = totalApprovedAmount.setScale(2, java.math.RoundingMode.HALF_UP);

        long total = approved + flagged + blocked;
        return new CustomerTransactionStatsView(
                total,
                normal,
                suspicious,
                highRisk,
                approved,
                flagged,
                blocked,
                totalApprovedAmount);
    }
}
