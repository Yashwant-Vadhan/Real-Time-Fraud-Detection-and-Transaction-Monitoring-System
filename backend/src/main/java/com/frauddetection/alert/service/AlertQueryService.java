package com.frauddetection.alert.service;

import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.domain.InvestigationStatusHistory;
import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.alert.repository.InvestigationStatusHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

    /**
     * Counts total alerts for a single customer.
     */
    public long countByCustomerId(UUID customerId) {
        return alertRepository.countByCustomerId(customerId);
    }

    /**
     * Batch-counts alerts per customer id (TECH_RULES §3.2 rule 8).
     */
    public Map<UUID, Long> countByCustomerIds(Set<UUID> customerIds) {
        if (customerIds == null || customerIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> counts = new HashMap<>(customerIds.size());
        for (FraudAlertRepository.CustomerAlertCountProjection row :
                alertRepository.countByCustomerIdIn(customerIds)) {
            counts.put(row.getCustomerId(), row.getTotal());
        }
        return counts;
    }

    public List<InvestigationStatusHistory> findStatusHistory(UUID alertId) {
        return historyRepository.findByAlertIdOrderByChangedAtAsc(alertId);
    }
}
