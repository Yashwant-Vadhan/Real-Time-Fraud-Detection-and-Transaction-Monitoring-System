package com.frauddetection.customer.service;

import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class CustomerProvisioningService {

    private final CustomerProfileRepository customerProfileRepository;

    public CustomerProvisioningService(CustomerProfileRepository customerProfileRepository) {
        this.customerProfileRepository = customerProfileRepository;
    }

    /**
     * Creates a customer profile for a newly registered user within the caller's transaction.
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public UUID createProfile(UUID userId, String registeredLocation, Instant now) {
        CustomerProfile profile = new CustomerProfile(
                UUID.randomUUID(),
                userId,
                registeredLocation,
                now);
        return customerProfileRepository.save(profile).getId();
    }
}
