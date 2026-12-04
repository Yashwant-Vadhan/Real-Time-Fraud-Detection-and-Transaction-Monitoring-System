package com.frauddetection.audit.dto;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.domain.AuditLog;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only audit log entry view returned by {@code GET /api/v1/admin/audit-logs} (DESIGN §10.5 D19).
 */
public record AuditLogResponse(
        Long id,
        UUID actorUserId,
        String actorEmail,
        String actorRole,
        AuditAction action,
        String entityType,
        String entityId,
        Map<String, Object> details,
        Instant createdAt
) {
    /**
     * Maps an {@link AuditLog} entity to an {@link AuditLogResponse}.
     */
    public static AuditLogResponse from(AuditLog entry) {
        return new AuditLogResponse(
                entry.getId(),
                entry.getActorUserId(),
                entry.getActorEmail(),
                entry.getActorRole(),
                entry.getAction(),
                entry.getEntityType(),
                entry.getEntityId(),
                entry.getDetails(),
                entry.getCreatedAt()
        );
    }
}
