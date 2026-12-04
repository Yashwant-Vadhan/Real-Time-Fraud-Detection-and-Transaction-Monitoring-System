package com.frauddetection.transaction.service;

import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.service.RiskAssessmentQueryService;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.Transaction;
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

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Admin read-only transaction search and detail service (DESIGN §10.5 D4 & D5).
 * Resolves customer search matches and names strictly via {@link CustomerQueryService}
 * batch methods with no cross-module joins or repository imports (TECH_RULES §3.2 rule 8).
 */
@Service
public class AdminTransactionQueryService {

    static final int CUSTOMER_SEARCH_LIMIT = 200;

    private final TransactionRepository transactionRepository;
    private final CustomerQueryService customerQueryService;
    private final RiskAssessmentQueryService riskAssessmentQueryService;
    private final AlertQueryService alertQueryService;

    public AdminTransactionQueryService(
            TransactionRepository transactionRepository,
            CustomerQueryService customerQueryService,
            RiskAssessmentQueryService riskAssessmentQueryService,
            AlertQueryService alertQueryService) {
        this.transactionRepository = transactionRepository;
        this.customerQueryService = customerQueryService;
        this.riskAssessmentQueryService = riskAssessmentQueryService;
        this.alertQueryService = alertQueryService;
    }

    /**
     * Searches all transactions with optional text search (merchant, customer name/email, exact id),
     * status/classification/type/customer/date filters, pagination (max 100), and whitelisted sorting.
     */
    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> searchForAdmin(
            String q,
            TransactionStatus status,
            RiskClassification riskClassification,
            TransactionType transactionType,
            UUID customerId,
            Instant from,
            Instant to,
            int page,
            int size,
            String sort) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "'from' timestamp must not be after 'to'.");
        }
        Pageable pageable = TransactionPaginationHelper.toPageable(page, size, sort);
        String trimmedQuery = (q == null || q.isBlank()) ? null : q.trim();
        UUID exactId = parseUuidOrNull(trimmedQuery);
        Set<UUID> matchingCustomerIds = trimmedQuery != null
                ? customerQueryService.findIdsByNameOrEmail(trimmedQuery, CUSTOMER_SEARCH_LIMIT)
                : Set.of();

        Specification<Transaction> spec = TransactionSpecifications.forAdmin(
                trimmedQuery,
                exactId,
                matchingCustomerIds,
                customerId,
                status,
                riskClassification,
                transactionType,
                from,
                to);
        Page<Transaction> txPage = transactionRepository.findAll(spec, pageable);

        Set<UUID> pageCustomerIds = txPage.getContent().stream()
                .map(Transaction::getCustomerId)
                .collect(Collectors.toSet());
        Map<UUID, String> namesByCustomerId = customerQueryService.findNamesByIds(pageCustomerIds);

        List<TransactionResponse> items = txPage.getContent().stream()
                .map(tx -> TransactionResponse.forAdmin(tx, namesByCustomerId.get(tx.getCustomerId())))
                .toList();

        return new PageResponse<>(
                items,
                txPage.getNumber(),
                txPage.getSize(),
                txPage.getTotalElements(),
                txPage.getTotalPages());
    }

    /**
     * Returns the full admin detail view for a transaction, including full risk explanation and snapshot.
     */
    @Transactional(readOnly = true)
    public TransactionDetailResponse getDetailForAdmin(UUID transactionId) {
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Transaction not found."));
        String customerName = customerQueryService.findNamesByIds(Set.of(tx.getCustomerId()))
                .get(tx.getCustomerId());
        RiskAssessmentView assessmentView = riskAssessmentQueryService
                .findAdminViewByTransactionId(tx.getId())
                .orElse(null);
        UUID alertId = alertQueryService.findByTransactionId(tx.getId())
                .map(AlertSummaryView::id)
                .orElse(null);
        return TransactionDetailResponse.forAdmin(tx, customerName, assessmentView, alertId);
    }

    /**
     * Returns total persisted transaction count for a customer profile.
     */
    @Transactional(readOnly = true)
    public long countByCustomerId(UUID customerId) {
        return transactionRepository.countByCustomerId(customerId);
    }

    private static UUID parseUuidOrNull(String value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
