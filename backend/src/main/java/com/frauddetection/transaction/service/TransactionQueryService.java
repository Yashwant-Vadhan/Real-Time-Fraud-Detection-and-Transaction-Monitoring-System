package com.frauddetection.transaction.service;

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
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Customer-scoped read-only transaction query service (DESIGN §10.4 C3 & C4).
 */
@Service
public class TransactionQueryService {

    private final TransactionRepository transactionRepository;
    private final RiskAssessmentQueryService riskAssessmentQueryService;

    public TransactionQueryService(
            TransactionRepository transactionRepository,
            RiskAssessmentQueryService riskAssessmentQueryService) {
        this.transactionRepository = transactionRepository;
        this.riskAssessmentQueryService = riskAssessmentQueryService;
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
        return TransactionDetailResponse.forCustomer(tx, assessmentView, null);
    }

    /**
     * Counts non-{@code MANUAL} (simulated) transactions created for {@code customerId}.
     */
    @Transactional(readOnly = true)
    public long countSimulatedByCustomerId(UUID customerId) {
        return transactionRepository.countByCustomerIdAndSourceNot(customerId, TransactionSource.MANUAL);
    }

    /**
     * Batch-counts transactions per customer id (TECH_RULES §3.2 rule 8).
     */
    @Transactional(readOnly = true)
    public Map<UUID, Long> countByCustomerIds(Set<UUID> customerIds) {
        if (customerIds == null || customerIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> counts = new HashMap<>(customerIds.size());
        for (TransactionRepository.CustomerCountProjection row :
                transactionRepository.countByCustomerIdIn(customerIds)) {
            counts.put(row.getCustomerId(), row.getTotal());
        }
        return counts;
    }

    /**
     * Counts total transactions for a single customer.
     */
    @Transactional(readOnly = true)
    public long countByCustomerId(UUID customerId) {
        return transactionRepository.countByCustomerId(customerId);
    }

    /**
     * Aggregates classification counts, status counts, and approved amount for one customer.
     */
    @Transactional(readOnly = true)
    public CustomerTransactionStatsView getCustomerStats(UUID customerId) {
        long normal = 0L;
        long suspicious = 0L;
        long highRisk = 0L;
        for (TransactionRepository.ClassificationCountProjection row :
                transactionRepository.countByRiskClassificationForCustomer(customerId)) {
            switch (row.getClassification()) {
                case NORMAL -> normal = row.getTotal();
                case SUSPICIOUS -> suspicious = row.getTotal();
                case HIGH_RISK -> highRisk = row.getTotal();
            }
        }

        long approved = 0L;
        long flagged = 0L;
        long blocked = 0L;
        for (TransactionRepository.StatusCountProjection row :
                transactionRepository.countByStatusForCustomer(customerId)) {
            switch (row.getStatus()) {
                case APPROVED -> approved = row.getTotal();
                case FLAGGED -> flagged = row.getTotal();
                case BLOCKED -> blocked = row.getTotal();
            }
        }

        BigDecimal totalApprovedAmount = transactionRepository
                .sumAmountByCustomerIdAndStatus(customerId, TransactionStatus.APPROVED)
                .setScale(2, RoundingMode.HALF_UP);

        return new CustomerTransactionStatsView(
                new ClassificationCounts(normal, suspicious, highRisk),
                new StatusCounts(approved, flagged, blocked),
                totalApprovedAmount);
    }

    public record ClassificationCounts(long normal, long suspicious, long highRisk) {
    }

    public record StatusCounts(long approved, long flagged, long blocked) {
    }

    public record CustomerTransactionStatsView(
            ClassificationCounts byClassification,
            StatusCounts byStatus,
            BigDecimal totalApprovedAmount) {
    }
}
