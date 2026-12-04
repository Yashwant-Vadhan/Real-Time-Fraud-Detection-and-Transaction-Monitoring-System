package com.frauddetection.audit.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.domain.AuditLog;
import com.frauddetection.audit.dto.AuditLogFilter;
import com.frauddetection.audit.dto.AuditLogResponse;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditQueryServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Test
    @SuppressWarnings("unchecked")
    void capsPageSizeAt100ClampsNegativePageAndSortsNewestFirst() {
        AuditQueryService service = new AuditQueryService(auditLogRepository);
        UUID actorId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-04T10:15:30Z");
        AuditLog entry = new AuditLog(
                actorId,
                "admin@fraud.local",
                "ADMIN",
                AuditAction.RULE_CONFIG_UPDATED,
                "RULE",
                "HIGH_VALUE",
                Map.of("weight", 25),
                createdAt);

        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(entry), inv.getArgument(1), 1));

        PageResponse<AuditLogResponse> response = service.search(
                new AuditLogFilter("admin", AuditAction.RULE_CONFIG_UPDATED, "RULE", null, null),
                -2,
                500);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(auditLogRepository).findAll(any(Specification.class), pageableCaptor.capture());

        Pageable usedPageable = pageableCaptor.getValue();
        assertThat(usedPageable.getPageNumber()).isZero();
        assertThat(usedPageable.getPageSize()).isEqualTo(100);
        assertThat(usedPageable.getSort().getOrderFor("createdAt"))
                .extracting(Sort.Order::getDirection)
                .isEqualTo(Sort.Direction.DESC);
        assertThat(usedPageable.getSort().getOrderFor("id"))
                .extracting(Sort.Order::getDirection)
                .isEqualTo(Sort.Direction.DESC);

        assertThat(response.content()).hasSize(1);
        assertThat(response.size()).isEqualTo(100);
        assertThat(response.content().get(0).actorEmail()).isEqualTo("admin@fraud.local");
        assertThat(response.content().get(0).action()).isEqualTo(AuditAction.RULE_CONFIG_UPDATED);
    }

    @Test
    void clampsSizeBelowOneToOne() {
        AuditQueryService service = new AuditQueryService(auditLogRepository);
        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(1), 0));

        PageResponse<AuditLogResponse> response = service.search(null, 0, 0);

        assertThat(response.size()).isEqualTo(1);
    }

    @Test
    void rejectsFromAfterToWithValidationError() {
        AuditQueryService service = new AuditQueryService(auditLogRepository);
        AuditLogFilter invalidRange = new AuditLogFilter(
                null,
                null,
                null,
                Instant.parse("2026-12-04T12:00:00Z"),
                Instant.parse("2026-12-04T11:00:00Z"));

        assertThatThrownBy(() -> service.search(invalidRange, 0, 20))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }
}
