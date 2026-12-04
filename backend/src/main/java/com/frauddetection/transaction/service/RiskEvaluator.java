package com.frauddetection.transaction.service;

import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * TEMPORARY Phase 2 port for transaction risk evaluation; replaced and deleted in {@code T3-012}.
 */
// TEMPORARY (T2-003): removed in T3-012 when RiskScoringEngine/FraudRuleEngine wires into TransactionProcessingService.
public interface RiskEvaluator {

    /**
     * Evaluates a candidate transaction and returns its risk outcome.
     */
    EvaluationOutcome evaluate(EvaluationCommand command);

    record EvaluationCommand(
            UUID transactionId,
            UUID customerId,
            BigDecimal amount,
            String merchantName,
            String merchantNormalized,
            TransactionType transactionType,
            String location,
            String locationNormalized,
            TransactionSource source,
            Instant timestamp
    ) {
    }

    record EvaluationOutcome(
            int riskScore,
            RiskClassification classification,
            TransactionStatus status,
            UUID alertId
    ) {
    }
}
