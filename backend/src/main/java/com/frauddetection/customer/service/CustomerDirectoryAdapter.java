package com.frauddetection.customer.service;

import com.frauddetection.auth.service.CustomerDirectoryPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Adapter implementing {@link CustomerDirectoryPort} inside {@code customer}.
 */
@Component
public class CustomerDirectoryAdapter implements CustomerDirectoryPort {

    private final CustomerQueryService customerQueryService;
    private final CustomerProvisioningService customerProvisioningService;

    public CustomerDirectoryAdapter(
            CustomerQueryService customerQueryService,
            CustomerProvisioningService customerProvisioningService) {
        this.customerQueryService = customerQueryService;
        this.customerProvisioningService = customerProvisioningService;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findCustomerIdByUserId(UUID userId) {
        return customerQueryService.findCustomerIdByUserId(userId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID createProfile(UUID userId, String registeredLocation, Instant now) {
        return customerProvisioningService.createProfile(userId, registeredLocation, now);
    }
}
