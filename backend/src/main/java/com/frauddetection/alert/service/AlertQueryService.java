package com.frauddetection.alert.service;

import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.domain.InvestigationStatusHistory;
import com.frauddetection.alert.dto.AlertStatusHistoryView;
import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.alert.repository.FraudAlertSpecifications;
import com.frauddetection.alert.repository.InvestigationStatusHistoryRepository;
import com.frauddetection.risk.domain.RiskClassification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-only query facade for fraud alerts and status history used by other modules.
 */
@Service
@Transactional(readOnly = true)
public class AlertQueryService {

    private final FraudAlertRepository alertRepository;
    private final InvestigationStatusHistoryRepository historyRepository;

    public AlertQueryService(
            FraudAlertRepository alertRepository,
            InvestigationStatusHistoryRepository historyRepository) {
        this.alertRepository = alertRepository;
        this.historyRepository = historyRepository;
    }

    public Optional<AlertSummaryView> findById(UUID alertId) {
        return alertRepository.findById(alertId).map(AlertSummaryView::from);
    }

    public Optional<AlertSummaryView> findByIdAndCustomerId(UUID alertId, UUID customerId) {
        return alertRepository.findByIdAndCustomerId(alertId, customerId).map(AlertSummaryView::from);
    }

    public Optional<AlertSummaryView> findByTransactionId(UUID transactionId) {
        return alertRepository.findByTransactionId(transactionId).map(AlertSummaryView::from);
    }

    /**
     * Batch-loads alerts keyed by transaction ID to avoid N+1 queries in list endpoints.
     */
    public Map<UUID, AlertSummaryView> findByTransactionIds(Collection<UUID> transactionIds) {
        if (transactionIds == null || transactionIds.isEmpty()) {
            return Map.of();
        }
        return alertRepository.findByTransactionIdIn(transactionIds).stream()
                .map(AlertSummaryView::from)
                .collect(Collectors.toMap(AlertSummaryView::transactionId, Function.identity()));
    }

    public long countByInvestigationStatus(InvestigationStatus status) {
        return alertRepository.countByInvestigationStatus(status);
    }

    public long countOpenByCustomerId(UUID customerId) {
        return alertRepository.countByCustomerIdAndInvestigationStatus(
                customerId, InvestigationStatus.UNDER_INVESTIGATION);
    }

    public List<InvestigationStatusHistory> findStatusHistory(UUID alertId) {
        return historyRepository.findByAlertIdOrderByChangedAtAsc(alertId);
    }

    /**
     * Returns status history entries as DTO views for cross-module callers.
     */
    public List<AlertStatusHistoryView> findStatusHistoryViews(UUID alertId) {
        return historyRepository.findByAlertIdOrderByChangedAtAsc(alertId).stream()
                .map(AlertStatusHistoryView::from)
                .toList();
    }

    /**
     * Searches fraud alerts using optional filters and pagination for cross-module admin queries.
     */
    public Page<AlertSummaryView> findAlerts(
            InvestigationStatus investigationStatus,
            RiskClassification riskClassification,
            UUID customerId,
            Instant from,
            Instant to,
            Pageable pageable) {
        return alertRepository.findAll(
                        FraudAlertSpecifications.filter(investigationStatus, riskClassification, customerId, from, to),
                        pageable)
                .map(AlertSummaryView::from);
    }

    /**
     * Batch-counts total alerts per customer id (TECH_RULES §3.2 rule 8).
     */
    public Map<UUID, Long> countByCustomerIds(Collection<UUID> customerIds) {
        if (customerIds == null || customerIds.isEmpty()) {
            return Map.of();
        }
        return alertRepository.countByCustomerIdInGroupByCustomerId(customerIds).stream()
                .collect(Collectors.toMap(
                        FraudAlertRepository.CustomerAlertCountProjection::getCustomerId,
                        FraudAlertRepository.CustomerAlertCountProjection::getCount));
    }
}
