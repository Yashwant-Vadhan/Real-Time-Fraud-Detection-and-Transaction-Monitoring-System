package com.frauddetection.transaction.service;

import com.frauddetection.alert.dto.CustomerAlertTransactionSummary;
import com.frauddetection.alert.service.CustomerAlertTransactionPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Adapter implementing {@link CustomerAlertTransactionPort} inside {@code transaction}.
 */
@Component
public class JpaCustomerAlertTransactionAdapter implements CustomerAlertTransactionPort {

    private final TransactionQueryService transactionQueryService;

    public JpaCustomerAlertTransactionAdapter(TransactionQueryService transactionQueryService) {
        this.transactionQueryService = transactionQueryService;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, CustomerAlertTransactionSummary> findCustomerSummariesByIds(
            UUID customerId,
            Collection<UUID> transactionIds) {
        return transactionQueryService.findCustomerSummariesByIds(customerId, transactionIds).entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> new CustomerAlertTransactionSummary(
                                e.getValue().amount(),
                                e.getValue().merchantName(),
                                e.getValue().transactionTimestamp(),
                                e.getValue().status().name())));
    }
}
