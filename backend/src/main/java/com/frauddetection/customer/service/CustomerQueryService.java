package com.frauddetection.customer.service;

import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Read-only query facade exposing customer identifiers and profiles across module boundaries.
 */
@Service
public class CustomerQueryService {

    private static final int MAX_SEARCH_LIMIT = 200;

    private final CustomerProfileRepository customerProfileRepository;
    private final UserQueryService userQueryService;

    public CustomerQueryService(
            CustomerProfileRepository customerProfileRepository,
            UserQueryService userQueryService) {
        this.customerProfileRepository = customerProfileRepository;
        this.userQueryService = userQueryService;
    }

    /**
     * Returns the customer profile id for the given user id, if present.
     */
    @Transactional(readOnly = true)
    public Optional<UUID> findCustomerIdByUserId(UUID userId) {
        return customerProfileRepository.findByUserId(userId).map(CustomerProfile::getId);
    }

    /**
     * Batch-resolves customer display names keyed by customer profile id (TECH_RULES §3.2 rule 8).
     */
    @Transactional(readOnly = true)
    public Map<UUID, String> findNamesByIds(Set<UUID> customerIds) {
        if (customerIds == null || customerIds.isEmpty()) {
            return Map.of();
        }
        List<CustomerProfile> profiles = customerProfileRepository.findByIdIn(customerIds);
        if (profiles.isEmpty()) {
            return Map.of();
        }
        Set<UUID> userIds = profiles.stream()
                .map(CustomerProfile::getUserId)
                .collect(Collectors.toSet());
        Map<UUID, String> namesByUserId = userQueryService.findNamesByIds(userIds);
        Map<UUID, String> result = new HashMap<>(profiles.size());
        for (CustomerProfile profile : profiles) {
            String name = namesByUserId.get(profile.getUserId());
            if (name != null) {
                result.put(profile.getId(), name);
            }
        }
        return result;
    }

    /**
     * Resolves up to {@code limit} (capped at 200) customer profile ids matching a name or email query.
     */
    @Transactional(readOnly = true)
    public Set<UUID> findIdsByNameOrEmail(String query, int limit) {
        if (query == null || query.isBlank() || limit <= 0) {
            return Set.of();
        }
        int effectiveLimit = Math.min(limit, MAX_SEARCH_LIMIT);
        Set<UUID> userIds = userQueryService.findIdsByNameOrEmail(query, effectiveLimit);
        if (userIds.isEmpty()) {
            return Set.of();
        }
        return customerProfileRepository.findByUserIdIn(userIds).stream()
                .map(CustomerProfile::getId)
                .limit(effectiveLimit)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Read-only projection of a customer profile for cross-module callers.
     */
    public record CustomerSummaryView(UUID customerId, UUID userId, String registeredLocation) {
    }

    /**
     * Returns a customer summary by customer profile id, if present.
     */
    @Transactional(readOnly = true)
    public Optional<CustomerSummaryView> findSummaryByCustomerId(UUID customerId) {
        return customerProfileRepository.findById(customerId)
                .map(p -> new CustomerSummaryView(p.getId(), p.getUserId(), p.getRegisteredLocation()));
    }
}
