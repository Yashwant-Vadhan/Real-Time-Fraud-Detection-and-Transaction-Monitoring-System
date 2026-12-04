package com.frauddetection.customer.service;

import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Read-only query facade exposing customer identifiers and profiles across module boundaries.
 */
@Service
public class CustomerQueryService {

    private final CustomerProfileRepository customerProfileRepository;

    public CustomerQueryService(CustomerProfileRepository customerProfileRepository) {
        this.customerProfileRepository = customerProfileRepository;
    }

    /**
     * Returns the customer profile id for the given user id, if present.
     */
    @Transactional(readOnly = true)
    public Optional<UUID> findCustomerIdByUserId(UUID userId) {
        return customerProfileRepository.findByUserId(userId).map(CustomerProfile::getId);
    }
}
