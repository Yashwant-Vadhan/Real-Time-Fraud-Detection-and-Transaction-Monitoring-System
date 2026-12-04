package com.frauddetection.customer.service;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Port declared by {@code customer} and implemented by {@code alert} to keep {@code customer}
 * free of direct dependencies on {@code alert} (TECH_RULES §3.2 rule 9).
 */
public interface CustomerAlertCountPort {

    /** Batch-counts alerts per customer id. */
    Map<UUID, Long> countByCustomerIds(Collection<UUID> customerIds);
}
