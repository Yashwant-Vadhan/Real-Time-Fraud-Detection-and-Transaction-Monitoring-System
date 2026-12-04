package com.frauddetection.fraud.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "fraud_rule_configurations")
public class FraudRuleConfiguration {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "rule_code", nullable = false, length = 40, updatable = false)
    private RuleCode ruleCode;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "weight", nullable = false)
    private short weight;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "params", columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> params;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FraudRuleConfiguration() {
    }

    public FraudRuleConfiguration(
            RuleCode ruleCode,
            boolean enabled,
            short weight,
            Map<String, Object> params,
            UUID updatedBy,
            Instant updatedAt) {
        this.ruleCode = Objects.requireNonNull(ruleCode, "ruleCode must not be null");
        this.enabled = enabled;
        this.weight = weight;
        this.params = params == null ? Map.of() : Map.copyOf(params);
        this.updatedBy = updatedBy;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public RuleCode getRuleCode() {
        return ruleCode;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public short getWeight() {
        return weight;
    }

    public Map<String, Object> getParams() {
        return params == null ? Map.of() : Map.copyOf(params);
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

    public void update(boolean enabled, short weight, Map<String, Object> params, UUID updatedBy, Instant updatedAt) {
        this.enabled = enabled;
        this.weight = weight;
        this.params = params == null ? Map.of() : Map.copyOf(params);
        this.updatedBy = updatedBy;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof FraudRuleConfiguration other)) {
            return false;
        }
        return ruleCode != null && ruleCode == other.ruleCode;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(ruleCode);
    }
}
