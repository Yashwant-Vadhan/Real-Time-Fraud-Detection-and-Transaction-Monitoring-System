package com.frauddetection.fraud.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "risk_classification_config")
public class RiskClassificationConfig {

    public static final short SINGLETON_ID = 1;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private short id;

    @Column(name = "suspicious_min", nullable = false)
    private short suspiciousMin;

    @Column(name = "high_risk_min", nullable = false)
    private short highRiskMin;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RiskClassificationConfig() {
    }

    public short getId() {
        return id;
    }

    public short getSuspiciousMin() {
        return suspiciousMin;
    }

    public short getHighRiskMin() {
        return highRiskMin;
    }

    public long getVersion() {
        return version;
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void update(short suspiciousMin, short highRiskMin, UUID updatedBy, Instant updatedAt) {
        this.suspiciousMin = suspiciousMin;
        this.highRiskMin = highRiskMin;
        this.updatedBy = updatedBy;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RiskClassificationConfig other)) {
            return false;
        }
        return id == other.id;
    }

    @Override
    public int hashCode() {
        return Short.hashCode(id);
    }
}
