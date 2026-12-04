package com.frauddetection.investigation.dto;

import java.time.Instant;
import java.util.UUID;

public record InvestigationNoteView(
        UUID id,
        ActorSummary author,
        String note,
        Instant createdAt
) {
}
