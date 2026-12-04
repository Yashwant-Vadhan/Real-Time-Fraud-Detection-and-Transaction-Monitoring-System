package com.frauddetection.investigation.dto;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.risk.domain.RiskClassification;

import java.time.Instant;
import java.util.UUID;

public record AdminAlertListItem(
        UUID id,
        UUID transactionId,
        UUID customerId,
        String customerName,
        short riskScore,
        RiskClassification riskClassification,
        AlertSeverity severity,
        InvestigationStatus investigationStatus,
        Instant createdAt
) {
}
