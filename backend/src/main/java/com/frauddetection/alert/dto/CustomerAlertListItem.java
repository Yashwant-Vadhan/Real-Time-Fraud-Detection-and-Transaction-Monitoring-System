package com.frauddetection.alert.dto;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.risk.domain.RiskClassification;

import java.time.Instant;
import java.util.UUID;

public record CustomerAlertListItem(
        UUID id,
        UUID transactionId,
        short riskScore,
        RiskClassification riskClassification,
        AlertSeverity severity,
        InvestigationStatus investigationStatus,
        Instant createdAt,
        CustomerAlertTransactionSummary transaction
) {
}
