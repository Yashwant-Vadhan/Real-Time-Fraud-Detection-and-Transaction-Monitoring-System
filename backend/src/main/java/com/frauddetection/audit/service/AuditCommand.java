package com.frauddetection.audit.service;

import com.frauddetection.audit.domain.AuditAction;

import java.util.Map;
import java.util.UUID;

public record AuditCommand(
        AuditAction action,
        UUID actorUserId,
        String actorEmail,
        String actorRole,
        String entityType,
        String entityId,
        Map<String, Object> details) {

    public static AuditCommand system(
            AuditAction action,
            String entityType,
            String entityId,
            Map<String, Object> details) {
        return new AuditCommand(action, null, null, "SYSTEM", entityType, entityId, details);
    }
}
