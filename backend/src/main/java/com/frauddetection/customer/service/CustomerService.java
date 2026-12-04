package com.frauddetection.customer.service;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Customer domain operations including per-customer pessimistic locking for screening.
 */
@Service
public class CustomerService {

    private final CustomerProfileRepository customerProfileRepository;
    private final EntityManager entityManager;

    public CustomerService(CustomerProfileRepository customerProfileRepository, EntityManager entityManager) {
        this.customerProfileRepository = customerProfileRepository;
        this.entityManager = entityManager;
    }

    /**
     * Acquires a {@code PESSIMISTIC_WRITE} lock on {@code customer_profiles} with a 10 s local lock timeout.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public CustomerQueryService.CustomerSummaryView lockForUpdate(UUID customerId) {
        entityManager.createNativeQuery("SET LOCAL lock_timeout = '10s'").executeUpdate();
        CustomerProfile profile = customerProfileRepository.findByIdForUpdate(customerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer profile not found."));
        return new CustomerQueryService.CustomerSummaryView(
                profile.getId(),
                profile.getUserId(),
                profile.getRegisteredLocation());
    }
}
