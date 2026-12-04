package com.frauddetection.alert.domain;

import com.frauddetection.risk.domain.RiskClassification;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Fraud alert generated for SUSPICIOUS or HIGH_RISK transactions (DESIGN §8.1).
 * Score, classification, and severity are immutable snapshots copied at creation.
 */
@Entity
@Table(name = "fraud_alerts")
public class FraudAlert {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "transaction_id", nullable = false, unique = true, updatable = false)
    private UUID transactionId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "risk_assessment_id", nullable = false, updatable = false)
    private UUID riskAssessmentId;

    @Column(name = "risk_score", nullable = false, updatable = false)
    private short riskScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_classification", nullable = false, length = 12, updatable = false)
    private RiskClassification riskClassification;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 10, updatable = false)
    private AlertSeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "investigation_status", nullable = false, length = 20)
    private InvestigationStatus investigationStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FraudAlert() {
    }

    public FraudAlert(
            UUID id,
            UUID transactionId,
            UUID customerId,
            UUID riskAssessmentId,
            short riskScore,
            RiskClassification riskClassification,
            AlertSeverity severity,
            InvestigationStatus investigationStatus,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.transactionId = Objects.requireNonNull(transactionId, "transactionId must not be null");
        this.customerId = Objects.requireNonNull(customerId, "customerId must not be null");
        this.riskAssessmentId = Objects.requireNonNull(riskAssessmentId, "riskAssessmentId must not be null");
        if (riskScore < 0 || riskScore > 100) {
            throw new IllegalArgumentException("riskScore must be between 0 and 100");
        }
        this.riskScore = riskScore;
        this.riskClassification = Objects.requireNonNull(riskClassification, "riskClassification must not be null");
        if (riskClassification == RiskClassification.NORMAL) {
            throw new IllegalArgumentException("FraudAlert cannot be created for NORMAL classification");
        }
        this.severity = Objects.requireNonNull(severity, "severity must not be null");
        this.investigationStatus = Objects.requireNonNull(investigationStatus, "investigationStatus must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    /**
     * Transitions investigation status; score, classification, and severity remain immutable.
     */
    public void updateInvestigationStatus(InvestigationStatus newStatus, Instant updatedAt) {
        this.investigationStatus = Objects.requireNonNull(newStatus, "newStatus must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getRiskAssessmentId() {
        return riskAssessmentId;
    }

    public short getRiskScore() {
        return riskScore;
    }

    public RiskClassification getRiskClassification() {
        return riskClassification;
    }

    public AlertSeverity getSeverity() {
        return severity;
    }

    public InvestigationStatus getInvestigationStatus() {
        return investigationStatus;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
