package com.frauddetection.investigation.domain;

import com.frauddetection.alert.domain.InvestigationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Persisted fraud case created at the first final decision on an alert and mirrored on later transitions (DESIGN §8.3).
 */
@Entity
@Table(name = "fraud_cases")
public class FraudCase {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Generated(event = EventType.INSERT)
    @Column(name = "case_number", insertable = false, updatable = false)
    private Long caseNumber;

    @Column(name = "alert_id", nullable = false, unique = true, updatable = false)
    private UUID alertId;

    @Column(name = "transaction_id", nullable = false, updatable = false)
    private UUID transactionId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private InvestigationStatus status;

    @Column(name = "final_findings", columnDefinition = "text", nullable = false)
    private String finalFindings;

    @Column(name = "decided_by", nullable = false)
    private UUID decidedBy;

    @Column(name = "decided_at", nullable = false)
    private Instant decidedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FraudCase() {
    }

    public FraudCase(
            UUID id,
            UUID alertId,
            UUID transactionId,
            UUID customerId,
            InvestigationStatus status,
            String finalFindings,
            UUID decidedBy,
            Instant decidedAt,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.alertId = Objects.requireNonNull(alertId, "alertId must not be null");
        this.transactionId = Objects.requireNonNull(transactionId, "transactionId must not be null");
        this.customerId = Objects.requireNonNull(customerId, "customerId must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.finalFindings = Objects.requireNonNull(finalFindings, "finalFindings must not be null");
        this.decidedBy = Objects.requireNonNull(decidedBy, "decidedBy must not be null");
        this.decidedAt = Objects.requireNonNull(decidedAt, "decidedAt must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void recordDecision(InvestigationStatus newStatus, String findings, UUID decidedBy, Instant now) {
        this.status = Objects.requireNonNull(newStatus, "newStatus must not be null");
        this.finalFindings = Objects.requireNonNull(findings, "findings must not be null");
        this.decidedBy = Objects.requireNonNull(decidedBy, "decidedBy must not be null");
        this.decidedAt = Objects.requireNonNull(now, "now must not be null");
        this.updatedAt = now;
    }

    /**
     * Reopens the case to {@code UNDER_INVESTIGATION} while retaining previous decision details until the next decision.
     */
    public void reopen(Instant now) {
        this.status = InvestigationStatus.UNDER_INVESTIGATION;
        this.updatedAt = Objects.requireNonNull(now, "now must not be null");
    }

    public UUID getId() {
        return id;
    }

    public Long getCaseNumber() {
        return caseNumber;
    }

    public UUID getAlertId() {
        return alertId;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public InvestigationStatus getStatus() {
        return status;
    }

    public String getFinalFindings() {
        return finalFindings;
    }

    public UUID getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
