package com.frauddetection.risk.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "risk_assessments")
public class RiskAssessment {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "transaction_id", nullable = false, unique = true, updatable = false)
    private UUID transactionId;

    @Column(name = "risk_score", nullable = false, updatable = false)
    private short riskScore;

    @Column(name = "raw_score", nullable = false, updatable = false)
    private int rawScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "classification", nullable = false, length = 12, updatable = false)
    private RiskClassification classification;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "triggered_rules", columnDefinition = "jsonb", nullable = false, updatable = false)
    private List<TriggeredRuleSnapshot> triggeredRules;

    @Column(name = "explanation", columnDefinition = "text", nullable = false, updatable = false)
    private String explanation;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "config_snapshot", columnDefinition = "jsonb", nullable = false, updatable = false)
    private AssessmentConfigSnapshot configSnapshot;

    @Column(name = "assessed_at", nullable = false, updatable = false)
    private Instant assessedAt;

    protected RiskAssessment() {
    }

    public RiskAssessment(
            UUID id,
            UUID transactionId,
            short riskScore,
            int rawScore,
            RiskClassification classification,
            List<TriggeredRuleSnapshot> triggeredRules,
            String explanation,
            AssessmentConfigSnapshot configSnapshot,
            Instant assessedAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.transactionId = Objects.requireNonNull(transactionId, "transactionId must not be null");
        this.riskScore = riskScore;
        this.rawScore = rawScore;
        this.classification = Objects.requireNonNull(classification, "classification must not be null");
        this.triggeredRules = triggeredRules == null ? List.of() : List.copyOf(triggeredRules);
        this.explanation = Objects.requireNonNull(explanation, "explanation must not be null");
        this.configSnapshot = Objects.requireNonNull(configSnapshot, "configSnapshot must not be null");
        this.assessedAt = Objects.requireNonNull(assessedAt, "assessedAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public short getRiskScore() {
        return riskScore;
    }

    public int getRawScore() {
        return rawScore;
    }

    public RiskClassification getClassification() {
        return classification;
    }

    public List<TriggeredRuleSnapshot> getTriggeredRules() {
        return triggeredRules == null ? List.of() : List.copyOf(triggeredRules);
    }

    public String getExplanation() {
        return explanation;
    }

    public AssessmentConfigSnapshot getConfigSnapshot() {
        return configSnapshot;
    }

    public Instant getAssessedAt() {
        return assessedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RiskAssessment other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
