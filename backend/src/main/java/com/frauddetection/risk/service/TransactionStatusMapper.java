package com.frauddetection.risk.service;

import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.ScreeningTransactionStatus;
import org.springframework.stereotype.Component;

/**
 * Maps {@link RiskClassification} to initial transaction status (DESIGN §6.7).
 */
@Component
public class TransactionStatusMapper {

    /**
     * Maps {@code NORMAL -> APPROVED}, {@code SUSPICIOUS -> FLAGGED}, {@code HIGH_RISK -> BLOCKED}.
     */
    public ScreeningTransactionStatus map(RiskClassification classification) {
        return switch (classification) {
            case NORMAL -> ScreeningTransactionStatus.APPROVED;
            case SUSPICIOUS -> ScreeningTransactionStatus.FLAGGED;
            case HIGH_RISK -> ScreeningTransactionStatus.BLOCKED;
        };
    }
}
