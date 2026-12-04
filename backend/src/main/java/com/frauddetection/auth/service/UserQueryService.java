package com.frauddetection.auth.service;

import com.frauddetection.auth.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Read-only query facade exposing user summary data across module boundaries.
 */
@Service
public class UserQueryService {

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
     * Finds a user summary by id.
     */
    @Transactional(readOnly = true)
    public Optional<UserSummaryView> findById(UUID userId) {
        return userRepository.findById(userId)
                .map(u -> new UserSummaryView(u.getId(), u.getName(), u.getEmail(), u.getRole().name(), u.isEnabled()));
    }
}
