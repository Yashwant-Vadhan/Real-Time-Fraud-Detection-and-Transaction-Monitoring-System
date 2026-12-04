package com.frauddetection.investigation.dto;

import com.frauddetection.alert.domain.InvestigationStatus;

import java.time.Instant;
import java.util.UUID;

public record FraudCaseListItem(
        UUID id,
        long caseNumber,
        UUID alertId,
        UUID transactionId,
        UUID customerId,
        String customerName,
        InvestigationStatus status,
        ActorSummary decidedBy,
        Instant decidedAt
) {
}
