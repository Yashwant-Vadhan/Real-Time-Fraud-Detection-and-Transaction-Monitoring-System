package com.frauddetection.investigation.service;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditCommand;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.investigation.domain.InvestigationNote;
import com.frauddetection.investigation.dto.InvestigationNoteView;
import com.frauddetection.investigation.repository.InvestigationNoteRepository;
import com.frauddetection.risk.domain.RiskClassification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvestigationNoteServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");

    @Mock
    private InvestigationNoteRepository noteRepository;

    @Mock
    private AlertQueryService alertQueryService;

    @Mock
    private UserQueryService userQueryService;

    @Mock
    private AuditService auditService;

    private InvestigationNoteService service;

    @BeforeEach
    void setUp() {
        service = new InvestigationNoteService(
                noteRepository,
                alertQueryService,
                userQueryService,
                auditService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void addNotePersistsTrimmedNoteAndRecordsAudit() {
        UUID alertId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        when(alertQueryService.findById(alertId)).thenReturn(Optional.of(new AlertSummaryView(
                alertId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                (short) 50, RiskClassification.SUSPICIOUS, AlertSeverity.STANDARD,
                InvestigationStatus.UNDER_INVESTIGATION, NOW, NOW)));
        when(userQueryService.findById(adminId)).thenReturn(Optional.of(
                new UserQueryService.UserSummaryView(adminId, "Investigator One", "inv@example.com", "ADMIN", true)));
        when(noteRepository.save(any(InvestigationNote.class))).thenAnswer(inv -> inv.getArgument(0));

        InvestigationNoteView view = service.addNote(alertId, adminId, "  Verified merchant invoice.  ");

        assertThat(view.author().id()).isEqualTo(adminId);
        assertThat(view.author().name()).isEqualTo("Investigator One");
        assertThat(view.note()).isEqualTo("Verified merchant invoice.");
        assertThat(view.createdAt()).isEqualTo(NOW);

        ArgumentCaptor<AuditCommand> auditCaptor = ArgumentCaptor.forClass(AuditCommand.class);
        verify(auditService).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().action()).isEqualTo(AuditAction.ALERT_NOTE_ADDED);
        assertThat(auditCaptor.getValue().entityType()).isEqualTo("ALERT");
        assertThat(auditCaptor.getValue().entityId()).isEqualTo(alertId.toString());
        assertThat(auditCaptor.getValue().details()).containsEntry("noteId", view.id().toString());
    }

    @Test
    void addNoteRejectsBlankAndOverLengthNotes() {
        UUID alertId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        assertThatThrownBy(() -> service.addNote(alertId, adminId, "   "))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        String tooLong = "a".repeat(2001);
        assertThatThrownBy(() -> service.addNote(alertId, adminId, tooLong))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        verifyNoInteractions(noteRepository, auditService);
    }

    @Test
    void addNoteThrowsNotFoundWhenAlertMissing() {
        UUID alertId = UUID.randomUUID();
        when(alertQueryService.findById(alertId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addNote(alertId, UUID.randomUUID(), "Checking alert"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void findByAlertIdBatchResolvesAuthors() {
        UUID alertId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        InvestigationNote note = new InvestigationNote(UUID.randomUUID(), alertId, adminId, "Note 1", NOW);
        when(noteRepository.findByAlertIdOrderByCreatedAtAsc(alertId)).thenReturn(List.of(note));
        when(userQueryService.findNamesByIds(Set.of(adminId))).thenReturn(Map.of(adminId, "Admin User"));

        List<InvestigationNoteView> views = service.findByAlertId(alertId);
        assertThat(views).hasSize(1);
        assertThat(views.getFirst().author().name()).isEqualTo("Admin User");
    }

    @Test
    void noteEntityAndRepositoryExposeNoUpdateOrDeleteMethods() {
        assertThat(Arrays.stream(InvestigationNote.class.getDeclaredMethods()).map(Method::getName))
                .noneMatch(name -> name.startsWith("set"));
        assertThat(Arrays.stream(InvestigationNoteRepository.class.getDeclaredMethods()).map(Method::getName))
                .noneMatch(name -> name.contains("delete") || name.contains("update"));
    }
}
