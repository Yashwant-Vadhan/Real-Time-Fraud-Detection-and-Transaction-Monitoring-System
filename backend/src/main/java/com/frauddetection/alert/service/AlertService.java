package com.frauddetection.alert.service;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.domain.InvestigationStatusHistory;
import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.alert.repository.InvestigationStatusHistoryRepository;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.risk.domain.RiskClassification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Creates fraud alerts and initial investigation status history rows (DESIGN §8.1).
 */
@Service
public class AlertService {

    static final String INITIAL_SYSTEM_COMMENT = "Alert created by system";

    private final FraudAlertRepository alertRepository;
    private final InvestigationStatusHistoryRepository historyRepository;
    private final Clock clock;

    public AlertService(
            FraudAlertRepository alertRepository,
            InvestigationStatusHistoryRepository historyRepository,
            Clock clock) {
        this.alertRepository = alertRepository;
        this.historyRepository = historyRepository;
        this.clock = clock;
    }

    /**
     * Creates a {@link FraudAlert} for a {@code SUSPICIOUS} or {@code HIGH_RISK} transaction
     * and inserts the initial {@code NULL -> UNDER_INVESTIGATION} history row by system.
     */
    @Transactional
    public FraudAlert createFor(
            UUID transactionId,
            UUID customerId,
            UUID riskAssessmentId,
            short riskScore,
            RiskClassification classification) {
        return createAlertEntity(transactionId, customerId, riskAssessmentId, riskScore, classification);
    }

    /**
     * Creates a {@link FraudAlert} for cross-module callers without exposing the JPA entity.
     */
    @Transactional
    public AlertSummaryView createAlertSummaryFor(
            UUID transactionId,
            UUID customerId,
            UUID riskAssessmentId,
            short riskScore,
            RiskClassification classification) {
        return AlertSummaryView.from(
                createAlertEntity(transactionId, customerId, riskAssessmentId, riskScore, classification));
    }

    /**
     * Updates an alert's investigation status and records a history row inside the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public AlertSummaryView transitionInvestigationStatus(
            UUID alertId,
            UUID adminId,
            InvestigationStatus targetStatus,
            String comment,
            Instant now) {
        FraudAlert alert = alertRepository.findById(alertId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Fraud alert not found."));
        InvestigationStatus previousStatus = alert.getInvestigationStatus();
        alert.updateInvestigationStatus(targetStatus, now);
        FraudAlert saved = alertRepository.save(alert);

        historyRepository.save(new InvestigationStatusHistory(
                UUID.randomUUID(),
                alertId,
                previousStatus,
                targetStatus,
                adminId,
                comment,
                now));

        return AlertSummaryView.from(saved);
    }

    private FraudAlert createAlertEntity(
            UUID transactionId,
            UUID customerId,
            UUID riskAssessmentId,
            short riskScore,
            RiskClassification classification) {
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(riskAssessmentId, "riskAssessmentId must not be null");
        Objects.requireNonNull(classification, "classification must not be null");

        AlertSeverity severity = switch (classification) {
            case SUSPICIOUS -> AlertSeverity.STANDARD;
            case HIGH_RISK -> AlertSeverity.URGENT;
            case NORMAL -> throw new IllegalArgumentException(
                    "Alerts cannot be created for NORMAL risk classification");
        };

        Instant now = clock.instant();
        FraudAlert alert = new FraudAlert(
                UUID.randomUUID(),
                transactionId,
                customerId,
                riskAssessmentId,
                riskScore,
                classification,
                severity,
                InvestigationStatus.UNDER_INVESTIGATION,
                now,
                now);
        FraudAlert saved = alertRepository.save(alert);

        InvestigationStatusHistory initialHistory = new InvestigationStatusHistory(
                UUID.randomUUID(),
                saved.getId(),
                null,
                InvestigationStatus.UNDER_INVESTIGATION,
                null,
                INITIAL_SYSTEM_COMMENT,
                now);
        historyRepository.save(initialHistory);

        return saved;
    }
}
