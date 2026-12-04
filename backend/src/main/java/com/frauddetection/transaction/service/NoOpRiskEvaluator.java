package com.frauddetection.transaction.service;

import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.TransactionStatus;
import org.springframework.stereotype.Component;

/**
 * TEMPORARY Phase 2 stub returning score 0, NORMAL, APPROVED without performing fraud detection.
 * Must be deleted in {@code T3-012} (DESIGN §3.3, TECH_RULES §3.3).
 */
// TEMPORARY (T2-003): must be deleted in T3-012.
@Component
public class NoOpRiskEvaluator implements RiskEvaluator {

    @Override
    public EvaluationOutcome evaluate(EvaluationCommand command) {
        return new EvaluationOutcome(0, RiskClassification.NORMAL, TransactionStatus.APPROVED, null);
    }
}
