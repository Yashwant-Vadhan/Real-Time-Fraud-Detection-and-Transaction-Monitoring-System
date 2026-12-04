package com.frauddetection.alert.service;

import com.frauddetection.alert.dto.CustomerAlertTransactionSummary;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Port declared by {@code alert} and implemented by {@code transaction} to load customer transaction
 * summaries without creating a {@code alert -> transaction} dependency cycle (TECH_RULES §3.2).
 */
public interface CustomerAlertTransactionPort {

    /** Batch-loads customer-owned transaction summaries keyed by transaction ID. */
    Map<UUID, CustomerAlertTransactionSummary> findCustomerSummariesByIds(
            UUID customerId,
            Collection<UUID> transactionIds);
}
