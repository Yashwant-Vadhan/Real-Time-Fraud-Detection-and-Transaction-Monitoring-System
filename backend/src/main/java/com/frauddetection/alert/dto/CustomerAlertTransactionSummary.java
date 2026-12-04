package com.frauddetection.alert.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record CustomerAlertTransactionSummary(
        BigDecimal amount,
        String merchantName,
        Instant transactionTimestamp,
        String status
) {
}
