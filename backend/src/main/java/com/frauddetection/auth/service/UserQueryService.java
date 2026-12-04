package com.frauddetection.auth.service;

import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.common.security.ActiveUserLookup;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-only query facade exposing user summary data across module boundaries.
 */
@Service
public class UserQueryService implements ActiveUserLookup {

    private static final int MAX_SEARCH_LIMIT = 200;

    private final UserRepository userRepository;

    public UserQueryService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Read-only projection of a user account for cross-module callers.
     */
    public record UserSummaryView(UUID id, String name, String email, String role, boolean enabled) {
    }

    /**
     * Read-only account view including {@code lastLoginAt} and {@code createdAt} for admin customer listings.
     */
    public record UserAccountView(
            UUID id,
            String name,
            String email,
            boolean enabled,
            Instant lastLoginAt,
            Instant createdAt) {
    }

    /**
     * Returns {@code true} if the user exists and is enabled.
     */
    @Override
    @Transactional(readOnly = true)
    public boolean isActive(UUID userId) {
        return userRepository.findById(userId)
                .map(User::isEnabled)
                .orElse(false);
    }

    /**
     * Finds a user summary by id.
     */
    @Transactional(readOnly = true)
    public Optional<UserSummaryView> findById(UUID userId) {
        return userRepository.findById(userId)
                .map(u -> new UserSummaryView(u.getId(), u.getName(), u.getEmail(), u.getRole().name(), u.isEnabled()));
    }

    /**
     * Batch-resolves display names for a set of user ids (TECH_RULES §3.2 rule 8).
     */
    @Transactional(readOnly = true)
    public Map<UUID, String> findNamesByIds(Set<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findByIdIn(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getName));
    }

    /**
     * Finds up to {@code limit} (capped at 200) user ids matching a case-insensitive name or email substring.
     */
    @Transactional(readOnly = true)
    public Set<UUID> findIdsByNameOrEmail(String query, int limit) {
        if (query == null || query.isBlank() || limit <= 0) {
            return Set.of();
        }
        int effectiveLimit = Math.min(limit, MAX_SEARCH_LIMIT);
        return new LinkedHashSet<>(
                userRepository.findIdsByNameOrEmailContaining(query.trim(), PageRequest.of(0, effectiveLimit)));
    }

    /**
     * Batch-loads full account views keyed by user id (TECH_RULES §3.2 rule 8).
     */
    @Transactional(readOnly = true)
    public Map<UUID, UserAccountView> findAccountViewsByIds(Set<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findByIdIn(userIds).stream()
                .map(u -> new UserAccountView(
                        u.getId(),
                        u.getName(),
                        u.getEmail(),
                        u.isEnabled(),
                        u.getLastLoginAt(),
                        u.getCreatedAt()))
                .collect(Collectors.toMap(UserAccountView::id, Function.identity()));
    }

    /**
     * Finds customer user ids matching optional {@code query} (name/email) and {@code enabled} state.
     */
    @Transactional(readOnly = true)
    public List<UUID> findCustomerIdsByFilter(String query, Boolean enabled) {
        String normalizedQuery = (query == null || query.isBlank()) ? null : query.trim();
        return userRepository.findIdsByRoleAndFilter(UserRole.CUSTOMER, enabled, normalizedQuery);
    }
}
