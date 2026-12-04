package com.frauddetection.audit.repository;

import com.frauddetection.audit.domain.AuditLog;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Append-only repository for {@link AuditLog}; intentionally exposes no update or delete methods.
 */
public interface AuditLogRepository extends Repository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {

    AuditLog save(AuditLog entity);

    Optional<AuditLog> findById(Long id);

    List<AuditLog> findAll();
}
