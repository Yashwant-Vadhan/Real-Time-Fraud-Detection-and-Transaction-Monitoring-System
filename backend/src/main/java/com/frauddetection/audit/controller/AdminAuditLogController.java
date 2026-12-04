package com.frauddetection.audit.controller;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.dto.AuditLogFilter;
import com.frauddetection.audit.dto.AuditLogResponse;
import com.frauddetection.audit.service.AuditQueryService;
import com.frauddetection.common.dto.PageResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Read-only admin endpoint for querying audit log entries (DESIGN §10.5 D19).
 */
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAuditLogController {

    private final AuditQueryService auditQueryService;

    public AdminAuditLogController(AuditQueryService auditQueryService) {
        this.auditQueryService = auditQueryService;
    }

    @GetMapping
    public PageResponse<AuditLogResponse> listAuditLogs(
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AuditLogFilter filter = new AuditLogFilter(actor, action, entityType, from, to);
        return auditQueryService.search(filter, page, size);
    }
}
