package com.frauddetection.audit.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.domain.AuditLog;
import com.frauddetection.audit.repository.AuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

/**
 * Append-only audit logging service with automatic detail sanitization.
 */
@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final Clock clock;

    public AuditService(AuditLogRepository auditLogRepository, Clock clock) {
        this.auditLogRepository = auditLogRepository;
        this.clock = clock;
    }

    /**
     * Records an audit entry inside the caller's active transaction.
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public AuditLog record(AuditCommand command) {
        return persist(command);
    }

    /**
     * Records an audit entry inside the caller's active transaction.
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public AuditLog record(
            AuditAction action,
            UUID actorUserId,
            String actorEmail,
            String actorRole,
            String entityType,
            String entityId,
            Map<String, Object> details) {
        return persist(new AuditCommand(action, actorUserId, actorEmail, actorRole, entityType, entityId, details));
    }

    /**
     * Records an audit entry in a new independent transaction so it survives caller rollbacks (e.g. LOGIN_FAILURE).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog recordInNewTransaction(AuditCommand command) {
        return persist(command);
    }

    private AuditLog persist(AuditCommand command) {
        Map<String, Object> sanitized = AuditDetailsSanitizer.sanitize(command.details());
        AuditLog entry = new AuditLog(
                command.actorUserId(),
                command.actorEmail(),
                command.actorRole(),
                command.action(),
                command.entityType(),
                command.entityId(),
                sanitized,
                clock.instant());
        return auditLogRepository.save(entry);
    }
}
