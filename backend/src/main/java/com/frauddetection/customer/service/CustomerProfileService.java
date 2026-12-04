package com.frauddetection.customer.service;

import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.dto.CustomerProfileResponse;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Provides customer profile views for the authenticated customer.
 */
@Service
public class CustomerProfileService {

    private final CurrentCustomerProvider currentCustomerProvider;
    private final CustomerProfileRepository customerProfileRepository;
    private final UserQueryService userQueryService;

    public CustomerProfileService(
            CurrentCustomerProvider currentCustomerProvider,
            CustomerProfileRepository customerProfileRepository,
            UserQueryService userQueryService) {
        this.currentCustomerProvider = currentCustomerProvider;
        this.customerProfileRepository = customerProfileRepository;
        this.userQueryService = userQueryService;
    }

    /**
     * Returns the profile of the currently authenticated customer.
     */
    @Transactional(readOnly = true)
    public CustomerProfileResponse getCurrentProfile() {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        CustomerProfile profile = customerProfileRepository.findById(customerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer profile not found."));
        UserQueryService.UserSummaryView user = userQueryService.findById(profile.getUserId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User account not found."));

        return new CustomerProfileResponse(
                profile.getId(),
                user.name(),
                user.email(),
                profile.getRegisteredLocation(),
                profile.getCreatedAt());
    }
}
