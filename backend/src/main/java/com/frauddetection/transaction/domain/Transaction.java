package com.frauddetection.transaction.domain;

import com.frauddetection.common.util.TextNormalizer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Simulated payment transaction entity mapped to {@code transactions} (V2).
 */
@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "merchant_name", nullable = false, length = 120)
    private String merchantName;

    @Column(name = "merchant_normalized", nullable = false, length = 120)
    private String merchantNormalized;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 10)
    private TransactionType transactionType;

    @Column(name = "location", nullable = false, length = 100)
    private String location;

    @Column(name = "location_normalized", nullable = false, length = 100)
    private String locationNormalized;

    @Column(name = "transaction_timestamp", nullable = false)
    private Instant transactionTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private TransactionStatus status;

    @Column(name = "risk_score", nullable = false)
    private short riskScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_classification", nullable = false, length = 12)
    private RiskClassification riskClassification;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private TransactionSource source;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Transaction() {
    }

    public Transaction(
            UUID id,
            UUID customerId,
            BigDecimal amount,
            String merchantName,
            TransactionType transactionType,
            String location,
            Instant transactionTimestamp,
            TransactionStatus status,
            int riskScore,
            RiskClassification riskClassification,
            TransactionSource source,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.customerId = Objects.requireNonNull(customerId, "customerId must not be null");
        this.amount = Objects.requireNonNull(amount, "amount must not be null").setScale(2, RoundingMode.HALF_UP);
        this.merchantName = Objects.requireNonNull(merchantName, "merchantName must not be null").trim();
        this.merchantNormalized = TextNormalizer.normalize(this.merchantName);
        this.transactionType = Objects.requireNonNull(transactionType, "transactionType must not be null");
        this.location = Objects.requireNonNull(location, "location must not be null").trim();
        this.locationNormalized = TextNormalizer.normalize(this.location);
        this.transactionTimestamp = Objects.requireNonNull(transactionTimestamp, "transactionTimestamp must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        if (riskScore < 0 || riskScore > 100) {
            throw new IllegalArgumentException("riskScore must be between 0 and 100");
        }
        this.riskScore = (short) riskScore;
        this.riskClassification = Objects.requireNonNull(riskClassification, "riskClassification must not be null");
        this.source = Objects.requireNonNull(source, "source must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getMerchantName() {
        return merchantName;
    }

    public String getMerchantNormalized() {
        return merchantNormalized;
    }

    public TransactionType getTransactionType() {
        return transactionType;
    }

    public String getLocation() {
        return location;
    }

    public String getLocationNormalized() {
        return locationNormalized;
    }

    public Instant getTransactionTimestamp() {
        return transactionTimestamp;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public int getRiskScore() {
        return riskScore;
    }

    public RiskClassification getRiskClassification() {
        return riskClassification;
    }

    public TransactionSource getSource() {
        return source;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Transaction other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
