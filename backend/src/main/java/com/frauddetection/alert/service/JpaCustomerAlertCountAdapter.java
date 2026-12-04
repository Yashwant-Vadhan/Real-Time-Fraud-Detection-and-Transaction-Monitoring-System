package com.frauddetection.alert.service;

import com.frauddetection.customer.service.CustomerAlertCountPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Adapter implementing {@link CustomerAlertCountPort} inside {@code alert}.
 */
@Component
public class JpaCustomerAlertCountAdapter implements CustomerAlertCountPort {

    private final AlertQueryService alertQueryService;

    public JpaCustomerAlertCountAdapter(AlertQueryService alertQueryService) {
        this.alertQueryService = alertQueryService;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Long> countByCustomerIds(Collection<UUID> customerIds) {
        return alertQueryService.countByCustomerIds(customerIds);
    }
}
