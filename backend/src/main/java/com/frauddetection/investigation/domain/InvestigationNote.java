package com.frauddetection.investigation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Append-only investigation note attached to a fraud alert (DESIGN §8.2, D8).
 */
@Entity
@Table(name = "investigation_notes")
public class InvestigationNote {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "alert_id", nullable = false, updatable = false)
    private UUID alertId;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(name = "note", columnDefinition = "text", nullable = false, updatable = false)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InvestigationNote() {
    }

    public InvestigationNote(
            UUID id,
            UUID alertId,
            UUID authorId,
            String note,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.alertId = Objects.requireNonNull(alertId, "alertId must not be null");
        this.authorId = Objects.requireNonNull(authorId, "authorId must not be null");
        if (note == null || note.isBlank() || note.length() > 2000) {
            throw new IllegalArgumentException("note must be between 1 and 2000 characters");
        }
        this.note = note;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAlertId() {
        return alertId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
