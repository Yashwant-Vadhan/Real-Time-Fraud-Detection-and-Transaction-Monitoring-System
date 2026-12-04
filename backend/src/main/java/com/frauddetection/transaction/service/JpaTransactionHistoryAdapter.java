package com.frauddetection.transaction.service;

import com.frauddetection.fraud.domain.HistoryEntry;
import com.frauddetection.fraud.domain.TransactionHistoryPort;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * JPA-backed implementation of {@link TransactionHistoryPort} using V2 composite indexes (DESIGN §6.1).
 * Candidate transactions are naturally excluded because screening runs before persistence.
 */
@Component
@Transactional(readOnly = true)
public class JpaTransactionHistoryAdapter implements TransactionHistoryPort {

    static final int MAX_WINDOW_ENTRIES = 1_000;
    static final int MAX_APPROVED_AMOUNTS_LIMIT = 1_000;

    private final TransactionRepository transactionRepository;

    public JpaTransactionHistoryAdapter(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    @Override
    public int countSince(UUID customerId, Instant since) {
        return Math.toIntExact(
                transactionRepository.countByCustomerIdAndTransactionTimestampGreaterThanEqual(customerId, since));
    }

    @Override
    public List<HistoryEntry> entriesSince(UUID customerId, Instant since) {
        return transactionRepository
                .findByCustomerIdAndTransactionTimestampGreaterThanEqualOrderByTransactionTimestampDesc(
                        customerId, since, PageRequest.of(0, MAX_WINDOW_ENTRIES))
                .stream()
                .map(t -> new HistoryEntry(t.getAmount(), t.getMerchantNormalized(), t.getTransactionTimestamp()))
                .toList();
    }

    @Override
    public List<BigDecimal> approvedAmounts(UUID customerId, Instant since, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        int boundedLimit = Math.min(limit, MAX_APPROVED_AMOUNTS_LIMIT);
        return transactionRepository.findAmountsByCustomerIdAndStatusSince(
                customerId,
                TransactionStatus.APPROVED,
                since,
                PageRequest.of(0, boundedLimit));
    }

    @Override
    public Optional<BigDecimal> maxApprovedAmount(UUID customerId, Instant since) {
        return transactionRepository.findMaxAmountByCustomerIdAndStatusSince(
                customerId, TransactionStatus.APPROVED, since);
    }

    @Override
    public int countApproved(UUID customerId, Instant since) {
        return Math.toIntExact(transactionRepository.countByCustomerIdAndStatusSince(
                customerId, TransactionStatus.APPROVED, since));
    }

    @Override
    public Set<String> approvedLocations(UUID customerId, Instant since) {
        return transactionRepository.findDistinctLocationsByCustomerIdAndStatusSince(
                customerId, TransactionStatus.APPROVED, since);
    }
}
