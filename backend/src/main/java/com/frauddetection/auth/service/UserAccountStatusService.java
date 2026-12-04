package com.frauddetection.auth.service;

import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * Updates user account enabled status for administrative customer status management (DESIGN §10.5 D15).
 */
@Service
public class UserAccountStatusService {

    private final UserRepository userRepository;
    private final Clock clock;

    public UserAccountStatusService(UserRepository userRepository, Clock clock) {
        this.userRepository = userRepository;
        this.clock = clock;
    }

    /**
     * Outcome of updating a user's {@code enabled} flag.
     */
    public record StatusChange(UUID userId, String name, String email, boolean beforeEnabled, boolean afterEnabled) {
    }

    /**
     * Sets {@code enabled} on the user account and returns before/after state.
     */
    @Transactional
    public StatusChange updateEnabled(UUID userId, boolean enabled) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer user account not found."));
        boolean before = user.isEnabled();
        user.setEnabled(enabled, clock.instant());
        userRepository.save(user);
        return new StatusChange(user.getId(), user.getName(), user.getEmail(), before, enabled);
    }
}
