package com.frauddetection.investigation.service;

import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditCommand;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.exception.ApiError;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.investigation.domain.InvestigationNote;
import com.frauddetection.investigation.dto.ActorSummary;
import com.frauddetection.investigation.dto.InvestigationNoteView;
import com.frauddetection.investigation.repository.InvestigationNoteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Append-only service for investigation notes on fraud alerts (DESIGN §10.5 D8).
 */
@Service
public class InvestigationNoteService {

    private final InvestigationNoteRepository noteRepository;
    private final AlertQueryService alertQueryService;
    private final UserQueryService userQueryService;
    private final AuditService auditService;
    private final Clock clock;

    public InvestigationNoteService(
            InvestigationNoteRepository noteRepository,
            AlertQueryService alertQueryService,
            UserQueryService userQueryService,
            AuditService auditService,
            Clock clock) {
        this.noteRepository = noteRepository;
        this.alertQueryService = alertQueryService;
        this.userQueryService = userQueryService;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * Appends a new investigation note (1–2000 chars) attributed to the admin and records {@code ALERT_NOTE_ADDED}.
     */
    @Transactional
    public InvestigationNoteView addNote(UUID alertId, UUID authorId, String rawNote) {
        Objects.requireNonNull(alertId, "alertId must not be null");
        Objects.requireNonNull(authorId, "authorId must not be null");

        String trimmed = rawNote == null ? "" : rawNote.trim();
        if (trimmed.isEmpty() || trimmed.length() > 2000) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Validation failed.",
                    List.of(new ApiError.FieldErrorDetail(
                            "note", "Note must be between 1 and 2000 characters")));
        }

        alertQueryService.findById(alertId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Fraud alert not found."));

        UserQueryService.UserSummaryView author = userQueryService.findById(authorId).orElse(null);
        String authorName = author != null ? author.name() : "Admin";
        String authorEmail = author != null ? author.email() : null;

        InvestigationNote saved = noteRepository.save(new InvestigationNote(
                UUID.randomUUID(),
                alertId,
                authorId,
                trimmed,
                clock.instant()));

        auditService.record(new AuditCommand(
                AuditAction.ALERT_NOTE_ADDED,
                authorId,
                authorEmail,
                "ADMIN",
                "ALERT",
                alertId.toString(),
                Map.of("noteId", saved.getId().toString())));

        return new InvestigationNoteView(
                saved.getId(),
                new ActorSummary(authorId, authorName),
                saved.getNote(),
                saved.getCreatedAt());
    }

    /**
     * Returns all notes for an alert ordered chronologically, batch-resolving author names.
     */
    @Transactional(readOnly = true)
    public List<InvestigationNoteView> findByAlertId(UUID alertId) {
        List<InvestigationNote> notes = noteRepository.findByAlertIdOrderByCreatedAtAsc(alertId);
        if (notes.isEmpty()) {
            return List.of();
        }
        Set<UUID> authorIds = notes.stream()
                .map(InvestigationNote::getAuthorId)
                .collect(Collectors.toSet());
        Map<UUID, String> names = userQueryService.findNamesByIds(authorIds);
        return notes.stream()
                .map(n -> new InvestigationNoteView(
                        n.getId(),
                        new ActorSummary(n.getAuthorId(), names.getOrDefault(n.getAuthorId(), "Admin")),
                        n.getNote(),
                        n.getCreatedAt()))
                .toList();
    }
}
