package com.frauddetection.transaction.dto;

import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionType;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Command object for {@code TransactionProcessingService.process(...)}.
 */
public record ProcessTransactionCommand(
        UUID customerId,
        BigDecimal amount,
        String merchantName,
        TransactionType transactionType,
        String location,
        TransactionSource source
) {
}
