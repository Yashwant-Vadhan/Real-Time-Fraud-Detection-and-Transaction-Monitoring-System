package com.frauddetection.alert.dto;

import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.domain.InvestigationStatusHistory;

import java.time.Instant;
import java.util.UUID;

/**
 * Read-only status history entry exposed by {@code alert} without leaking the JPA entity.
 */
public record AlertStatusHistoryView(
        UUID id,
        UUID alertId,
        InvestigationStatus fromStatus,
        InvestigationStatus toStatus,
        UUID changedBy,
        String comment,
        Instant changedAt
) {
    public static AlertStatusHistoryView from(InvestigationStatusHistory row) {
        return new AlertStatusHistoryView(
                row.getId(),
                row.getAlertId(),
                row.getFromStatus(),
                row.getToStatus(),
                row.getChangedBy(),
                row.getComment(),
                row.getChangedAt());
    }
}
