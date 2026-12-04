package com.frauddetection.investigation.dto;

import com.frauddetection.alert.domain.InvestigationStatus;

import java.time.Instant;
import java.util.UUID;

public record FraudCaseSummaryView(
        UUID id,
        long caseNumber,
        InvestigationStatus status,
        String finalFindings,
        ActorSummary decidedBy,
        Instant decidedAt
) {
}
