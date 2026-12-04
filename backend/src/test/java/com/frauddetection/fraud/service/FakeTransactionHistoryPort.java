package com.frauddetection.fraud.service;

import com.frauddetection.fraud.domain.HistoryEntry;
import com.frauddetection.fraud.domain.TransactionHistoryPort;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Deterministic in-memory {@link TransactionHistoryPort} test double for rule unit tests.
 */
final class FakeTransactionHistoryPort implements TransactionHistoryPort {

    record StoredTx(
            UUID customerId,
            BigDecimal amount,
            String merchantNormalized,
            String locationNormalized,
            boolean approved,
            Instant timestamp
    ) {
    }

    private final List<StoredTx> transactions;

    FakeTransactionHistoryPort(List<StoredTx> transactions) {
        this.transactions = List.copyOf(transactions);
    }

    @Override
    public int countSince(UUID customerId, Instant since) {
        return (int) transactions.stream()
                .filter(t -> t.customerId().equals(customerId) && !t.timestamp().isBefore(since))
                .count();
    }

    @Override
    public List<HistoryEntry> entriesSince(UUID customerId, Instant since) {
        return transactions.stream()
                .filter(t -> t.customerId().equals(customerId) && !t.timestamp().isBefore(since))
                .map(t -> new HistoryEntry(t.amount(), t.merchantNormalized(), t.timestamp()))
                .toList();
    }

    @Override
    public List<BigDecimal> approvedAmounts(UUID customerId, Instant since, int limit) {
        return transactions.stream()
                .filter(t -> t.customerId().equals(customerId) && t.approved() && !t.timestamp().isBefore(since))
                .sorted(Comparator.comparing(StoredTx::timestamp).reversed())
                .limit(limit)
                .map(StoredTx::amount)
                .toList();
    }

    @Override
    public Optional<BigDecimal> maxApprovedAmount(UUID customerId, Instant since) {
        return transactions.stream()
                .filter(t -> t.customerId().equals(customerId) && t.approved() && !t.timestamp().isBefore(since))
                .map(StoredTx::amount)
                .max(BigDecimal::compareTo);
    }

    @Override
    public int countApproved(UUID customerId, Instant since) {
        return (int) transactions.stream()
                .filter(t -> t.customerId().equals(customerId) && t.approved() && !t.timestamp().isBefore(since))
                .count();
    }

    @Override
    public Set<String> approvedLocations(UUID customerId, Instant since) {
        Set<String> locations = new HashSet<>();
        for (StoredTx t : transactions) {
            if (t.customerId().equals(customerId) && t.approved() && !t.timestamp().isBefore(since)) {
                locations.add(t.locationNormalized());
            }
        }
        return Set.copyOf(locations);
    }
}
