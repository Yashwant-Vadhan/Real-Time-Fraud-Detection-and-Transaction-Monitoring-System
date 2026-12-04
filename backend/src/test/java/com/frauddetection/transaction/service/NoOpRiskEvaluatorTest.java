package com.frauddetection.transaction.service;

import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NoOpRiskEvaluatorTest {

    @Test
    void returnsZeroNormalApprovedOutcome() {
        NoOpRiskEvaluator evaluator = new NoOpRiskEvaluator();
        var cmd = new RiskEvaluator.EvaluationCommand(
                UUID.randomUUID(),
                UUID.randomUUID(),
                new BigDecimal("1000.00"),
                "Test Store",
                "test store",
                TransactionType.UPI,
                "Chennai",
                "chennai",
                TransactionSource.MANUAL,
                Instant.parse("2026-12-04T10:00:00Z"));

        RiskEvaluator.EvaluationOutcome outcome = evaluator.evaluate(cmd);

        assertThat(outcome.riskScore()).isZero();
        assertThat(outcome.classification()).isEqualTo(RiskClassification.NORMAL);
        assertThat(outcome.status()).isEqualTo(TransactionStatus.APPROVED);
        assertThat(outcome.alertId()).isNull();
    }
}
