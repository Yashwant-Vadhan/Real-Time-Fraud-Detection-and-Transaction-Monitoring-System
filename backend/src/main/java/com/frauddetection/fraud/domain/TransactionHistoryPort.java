package com.frauddetection.fraud.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Port declared by {@code fraud} and implemented by {@code transaction} to prevent module cycles (DESIGN §6.1).
 */
public interface TransactionHistoryPort {

    /** Counts all transactions (all statuses) for {@code customerId} at or after {@code since}. */
    int countSince(UUID customerId, Instant since);

    /** Returns transaction history entries (all statuses) for {@code customerId} at or after {@code since}. */
    List<HistoryEntry> entriesSince(UUID customerId, Instant since);

    /** Returns up to {@code limit} approved transaction amounts newest-first at or after {@code since}. */
    List<BigDecimal> approvedAmounts(UUID customerId, Instant since, int limit);

    /** Returns the maximum approved transaction amount at or after {@code since}, if any. */
    Optional<BigDecimal> maxApprovedAmount(UUID customerId, Instant since);

    /** Counts approved transactions at or after {@code since}. */
    int countApproved(UUID customerId, Instant since);

    /** Returns distinct normalized locations from approved transactions at or after {@code since}. */
    Set<String> approvedLocations(UUID customerId, Instant since);
}
