package com.frauddetection.fraud.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public record HistoryEntry(
        BigDecimal amount,
        String merchantNormalized,
        Instant timestamp
) {
    public HistoryEntry {
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(merchantNormalized, "merchantNormalized must not be null");
        Objects.requireNonNull(timestamp, "timestamp must not be null");
    }
}
