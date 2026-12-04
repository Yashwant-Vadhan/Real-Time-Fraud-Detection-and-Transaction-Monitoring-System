package com.frauddetection.alert.dto;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.dto.RiskAssessmentView;

import java.time.Instant;
import java.util.UUID;

/**
 * Customer-facing alert detail (DESIGN §10.4 C7).
 * Intentionally excludes investigation notes, findings, status history, case, and rule configuration.
 */
public record CustomerAlertDetailResponse(
        UUID id,
        UUID transactionId,
        short riskScore,
        RiskClassification riskClassification,
        AlertSeverity severity,
        InvestigationStatus investigationStatus,
        Instant createdAt,
        CustomerAlertTransactionSummary transaction,
        RiskAssessmentView riskAssessment
) {
}
