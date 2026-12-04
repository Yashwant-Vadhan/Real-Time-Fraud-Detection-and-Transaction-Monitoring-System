package com.frauddetection.alert.dto;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.risk.domain.RiskClassification;

import java.time.Instant;
import java.util.UUID;

/**
 * Read-only summary projection of a {@link FraudAlert} for cross-module queries.
 */
public record AlertSummaryView(
        UUID id,
        UUID transactionId,
        UUID customerId,
        UUID riskAssessmentId,
        short riskScore,
        RiskClassification riskClassification,
        AlertSeverity severity,
        InvestigationStatus investigationStatus,
        Instant createdAt,
        Instant updatedAt
) {
    public static AlertSummaryView from(FraudAlert alert) {
        return new AlertSummaryView(
                alert.getId(),
                alert.getTransactionId(),
                alert.getCustomerId(),
                alert.getRiskAssessmentId(),
                alert.getRiskScore(),
                alert.getRiskClassification(),
                alert.getSeverity(),
                alert.getInvestigationStatus(),
                alert.getCreatedAt(),
                alert.getUpdatedAt());
    }
}
