package com.frauddetection.fraud.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record CandidateTransaction(
        UUID customerId,
        BigDecimal amount,
        String merchantName,
        String merchantNormalized,
        String transactionType,
        String location,
        String locationNormalized,
        Instant timestamp
) {
    public CandidateTransaction {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(merchantName, "merchantName must not be null");
        Objects.requireNonNull(merchantNormalized, "merchantNormalized must not be null");
        Objects.requireNonNull(transactionType, "transactionType must not be null");
        Objects.requireNonNull(location, "location must not be null");
        Objects.requireNonNull(locationNormalized, "locationNormalized must not be null");
        Objects.requireNonNull(timestamp, "timestamp must not be null");
    }
}
