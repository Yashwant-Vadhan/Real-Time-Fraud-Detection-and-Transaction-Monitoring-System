package com.frauddetection.audit.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.domain.AuditLog;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AuditServiceIT extends AbstractIntegrationTest {

    @Autowired
    private AuditService auditService;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void recordsSanitizedAuditLogAndSurvivesRollbackWithRequiresNew() {
        transactionTemplate.executeWithoutResult(status -> {
            auditService.recordInNewTransaction(new AuditCommand(
                    AuditAction.LOGIN_FAILURE,
                    null,
                    "bad@example.com",
                    "ANONYMOUS",
                    "USER",
                    null,
                    Map.of("email", "bad@example.com", "password", "wrong", "token", "abc")));
            status.setRollbackOnly();
        });

        List<AuditLog> logs = auditLogRepository.findAll();
        assertThat(logs).hasSize(1);
        AuditLog log = logs.get(0);
        assertThat(log.getAction()).isEqualTo(AuditAction.LOGIN_FAILURE);
        assertThat(log.getDetails()).containsExactly(Map.entry("email", "bad@example.com"));
    }
}
