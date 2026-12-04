package com.frauddetection.transaction.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Transaction list item matching DESIGN §10.2.
 * {@code customerName} is populated only on admin views and omitted on customer views.
 */
public record TransactionResponse(
        UUID id,
        UUID customerId,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        String customerName,
        BigDecimal amount,
        String currency,
        String merchantName,
        TransactionType transactionType,
        String location,
        Instant transactionTimestamp,
        TransactionStatus status,
        int riskScore,
        RiskClassification riskClassification,
        TransactionSource source
) {
    /** Maps a transaction entity to the customer list view (omitting {@code customerName}). */
    public static TransactionResponse forCustomer(Transaction tx) {
        return from(tx, null);
    }

    /** Maps a transaction entity to the admin list view (including {@code customerName}). */
    public static TransactionResponse forAdmin(Transaction tx, String customerName) {
        return from(tx, customerName);
    }

    /** Maps a customer {@link TransactionDetailResponse} to a customer {@link TransactionResponse}. */
    public static TransactionResponse fromDetail(TransactionDetailResponse detail) {
        return new TransactionResponse(
                detail.id(),
                detail.customerId(),
                null,
                detail.amount(),
                detail.currency(),
                detail.merchantName(),
                detail.transactionType(),
                detail.location(),
                detail.transactionTimestamp(),
                detail.status(),
                detail.riskScore(),
                detail.riskClassification(),
                detail.source());
    }

    private static TransactionResponse from(Transaction tx, String customerName) {
        return new TransactionResponse(
                tx.getId(),
                tx.getCustomerId(),
                customerName,
                tx.getAmount(),
                "INR",
                tx.getMerchantName(),
                tx.getTransactionType(),
                tx.getLocation(),
                tx.getTransactionTimestamp(),
                tx.getStatus(),
                tx.getRiskScore(),
                tx.getRiskClassification(),
                tx.getSource());
    }
}
