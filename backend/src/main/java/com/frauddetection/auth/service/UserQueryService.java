package com.frauddetection.auth.service;

import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.repository.UserRepository;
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
import java.util.stream.Collectors;

/**
 * Read-only query facade exposing user summary data across module boundaries.
 */
@Service
public class UserQueryService {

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
     * Detailed read-only projection of a user account including last login timestamp.
     */
    public record UserDetailView(
            UUID id,
            String name,
            String email,
            String role,
            boolean enabled,
            Instant lastLoginAt) {
    }

    /**
     * Finds a user summary by id.
     */
    @Transactional(readOnly = true)
    public Optional<UserSummaryView> findById(UUID userId) {
        return userRepository.findById(userId)
                .map(UserQueryService::toSummaryView);
    }

    /**
     * Finds a detailed user view by id.
     */
    @Transactional(readOnly = true)
    public Optional<UserDetailView> findDetailById(UUID userId) {
        return userRepository.findById(userId)
                .map(u -> new UserDetailView(
                        u.getId(), u.getName(), u.getEmail(), u.getRole().name(), u.isEnabled(), u.getLastLoginAt()));
    }

    /**
     * Batch-resolves user summaries keyed by user id.
     */
    @Transactional(readOnly = true)
    public Map<UUID, UserSummaryView> findSummariesByIds(Set<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findByIdIn(userIds).stream()
                .collect(Collectors.toMap(User::getId, UserQueryService::toSummaryView));
    }

    /**
     * Returns customer user ids matching optional name/email substring and enabled flag.
     */
    @Transactional(readOnly = true)
    public Set<UUID> findCustomerUserIds(String query, Boolean enabled) {
        String trimmed = (query == null || query.isBlank()) ? null : query.trim();
        List<UUID> ids;
        if (trimmed == null && enabled == null) {
            ids = userRepository.findIdsByRole(UserRole.CUSTOMER);
        } else if (trimmed == null) {
            ids = userRepository.findIdsByRoleAndEnabled(UserRole.CUSTOMER, enabled);
        } else if (enabled == null) {
            ids = userRepository.findIdsByRoleAndNameOrEmailContaining(UserRole.CUSTOMER, trimmed);
        } else {
            ids = userRepository.findIdsByRoleAndEnabledAndNameOrEmailContaining(UserRole.CUSTOMER, enabled, trimmed);
        }
        return new LinkedHashSet<>(ids);
    }

    private static UserSummaryView toSummaryView(User user) {
        return new UserSummaryView(
                user.getId(), user.getName(), user.getEmail(), user.getRole().name(), user.isEnabled());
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
}
