package com.frauddetection.audit.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.domain.AuditLog;
import com.frauddetection.audit.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Test
    void recordsSanitizedAuditEntryWithClockTimestamp() {
        Instant fixed = Instant.parse("2026-12-04T10:00:00Z");
        AuditService service = new AuditService(auditLogRepository, Clock.fixed(fixed, ZoneOffset.UTC));
        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(inv -> inv.getArgument(0));

        UUID actorId = UUID.randomUUID();
        service.record(
                AuditAction.USER_REGISTERED,
                actorId,
                "alice@example.com",
                "CUSTOMER",
                "USER",
                actorId.toString(),
                Map.of("email", "alice@example.com", "password", "secret123"));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());

        AuditLog saved = captor.getValue();
        assertThat(saved.getAction()).isEqualTo(AuditAction.USER_REGISTERED);
        assertThat(saved.getActorUserId()).isEqualTo(actorId);
        assertThat(saved.getCreatedAt()).isEqualTo(fixed);
        assertThat(saved.getDetails()).containsOnlyKeys("email");
    }
}
