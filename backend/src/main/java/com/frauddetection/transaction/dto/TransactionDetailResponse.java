package com.frauddetection.transaction.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Detailed transaction response matching DESIGN §10.2 & §10.7.
 * {@code customerName} is omitted on customer views; {@code alertId} is always serialized (nullable).
 * {@code riskScore} and {@code riskAssessment.riskScore} are deterministic rule-based indicators (0..100),
 * not a probability of fraud (FR-RSK-05).
 */
public record TransactionDetailResponse(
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
        TransactionSource source,
        RiskAssessmentView riskAssessment,
        UUID alertId
) {
    /**
     * Maps a persisted {@link Transaction} and {@link RiskAssessmentView} to a customer-view detail response.
     */
    public static TransactionDetailResponse forCustomer(
            Transaction tx,
            RiskAssessmentView riskAssessment,
            UUID alertId) {
        return new TransactionDetailResponse(
                tx.getId(),
                tx.getCustomerId(),
                null,
                tx.getAmount(),
                "INR",
                tx.getMerchantName(),
                tx.getTransactionType(),
                tx.getLocation(),
                tx.getTransactionTimestamp(),
                tx.getStatus(),
                tx.getRiskScore(),
                tx.getRiskClassification(),
                tx.getSource(),
                riskAssessment,
                alertId);
    }

    /**
     * Maps a persisted {@link Transaction} and admin {@link RiskAssessmentView} to an admin detail response.
     */
    public static TransactionDetailResponse forAdmin(
            Transaction tx,
            String customerName,
            RiskAssessmentView riskAssessment,
            UUID alertId) {
        return new TransactionDetailResponse(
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
                tx.getSource(),
                riskAssessment,
                alertId);
    }
}
