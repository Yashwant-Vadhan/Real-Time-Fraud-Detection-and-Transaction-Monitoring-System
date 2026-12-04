package com.frauddetection.audit.service;

import com.frauddetection.audit.domain.AuditLog;
import com.frauddetection.audit.dto.AuditLogFilter;
import com.frauddetection.audit.dto.AuditLogResponse;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Read-only query service for searching and paginating audit logs.
 */
@Service
public class AuditQueryService {

    public static final int MAX_PAGE_SIZE = 100;
    private static final Sort NEWEST_FIRST = Sort.by(
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("id"));

    private final AuditLogRepository auditLogRepository;

    public AuditQueryService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * Queries audit logs matching the given filter, ordered newest-first with page size capped at 100.
     */
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> search(AuditLogFilter filter, int page, int size) {
        AuditLogFilter effectiveFilter = filter != null ? filter : new AuditLogFilter(null, null, null, null, null);
        if (effectiveFilter.from() != null
                && effectiveFilter.to() != null
                && effectiveFilter.from().isAfter(effectiveFilter.to())) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "'from' must not be after 'to'");
        }

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, NEWEST_FIRST);

        Page<AuditLogResponse> results = auditLogRepository
                .findAll(buildSpecification(effectiveFilter), pageable)
                .map(AuditLogResponse::from);
        return PageResponse.from(results);
    }

    private static Specification<AuditLog> buildSpecification(AuditLogFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.actor() != null && !filter.actor().isBlank()) {
                String pattern = "%" + escapeLike(filter.actor().trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.lower(root.get("actorEmail")), pattern, '\\'));
            }
            if (filter.action() != null) {
                predicates.add(cb.equal(root.get("action"), filter.action()));
            }
            if (filter.entityType() != null && !filter.entityType().isBlank()) {
                predicates.add(cb.equal(
                        cb.upper(root.get("entityType")),
                        filter.entityType().trim().toUpperCase(Locale.ROOT)));
            }
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), filter.to()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
