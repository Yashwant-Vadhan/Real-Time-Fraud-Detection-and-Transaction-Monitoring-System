package com.frauddetection.customer.service;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Single authoritative resolver mapping the authenticated JWT {@code sub} claim
 * to the owning {@code customer_profiles.id}.
 */
@Component
public class CurrentCustomerProvider {

    private final CustomerProfileRepository customerProfileRepository;

    public CurrentCustomerProvider(CustomerProfileRepository customerProfileRepository) {
        this.customerProfileRepository = customerProfileRepository;
    }

    /**
     * Resolves the current authenticated customer's profile id from the security context.
     */
    @Transactional(readOnly = true)
    public UUID getCurrentCustomerId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Authentication is required.");
        }
        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "Authentication is required.", ex);
        }
        return customerProfileRepository.findByUserId(userId)
                .map(CustomerProfile::getId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer profile not found."));
    }
}
