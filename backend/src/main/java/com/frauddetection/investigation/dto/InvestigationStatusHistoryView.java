package com.frauddetection.investigation.dto;

import com.frauddetection.alert.domain.InvestigationStatus;

import java.time.Instant;

public record InvestigationStatusHistoryView(
        InvestigationStatus fromStatus,
        InvestigationStatus toStatus,
        ActorSummary changedBy,
        String comment,
        Instant changedAt
) {
}
