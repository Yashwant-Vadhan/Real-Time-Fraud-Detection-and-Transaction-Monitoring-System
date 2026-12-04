package com.frauddetection.audit.dto;

import com.frauddetection.audit.domain.AuditAction;

import java.time.Instant;

/**
 * Query filter criteria for searching audit log entries.
 */
public record AuditLogFilter(
        String actor,
        AuditAction action,
        String entityType,
        Instant from,
        Instant to
) {
}
