package com.frauddetection.auth.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditCommand;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.dto.CurrentUserResponse;
import com.frauddetection.auth.dto.LoginRequest;
import com.frauddetection.auth.dto.LoginResponse;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.common.security.JwtProperties;
import com.frauddetection.common.security.JwtTokenService;
import com.frauddetection.customer.service.CustomerQueryService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Authenticates users, issues JWT access tokens, enforces login throttling, and resolves {@code /auth/me}.
 */
@Service
public class LoginService {

    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password.";
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final UserRepository userRepository;
    private final CustomerQueryService customerQueryService;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final JwtProperties jwtProperties;
    private final AuditService auditService;
    private final Clock clock;
    private final String dummyPasswordHash;

    public LoginService(
            UserRepository userRepository,
            CustomerQueryService customerQueryService,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            JwtProperties jwtProperties,
            AuditService auditService,
            Clock clock) {
        this.userRepository = userRepository;
        this.customerQueryService = customerQueryService;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.jwtProperties = jwtProperties;
        this.auditService = auditService;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode("timing-equalizer-placeholder-secret");
    }

    /**
     * Authenticates a user by email and password, enforcing 5-failure lockout and auditing the outcome.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        Optional<User> maybeUser = userRepository.findByEmailIgnoreCase(normalizedEmail);

        if (maybeUser.isEmpty()) {
            // Equalize response timing against the valid-email path.
            passwordEncoder.matches(request.password(), dummyPasswordHash);
            recordFailure(null, normalizedEmail, null);
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
        }

        User user = maybeUser.get();
        Instant now = clock.instant();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            recordFailure(user.getId(), user.getEmail(), user.getRole().name());
            throw new ApiException(
                    ErrorCode.ACCOUNT_LOCKED,
                    "Account is temporarily locked due to repeated failed login attempts.");
        }

        boolean passwordMatches = passwordEncoder.matches(request.password(), user.getPasswordHash());
        if (!user.isEnabled()) {
            recordFailure(user.getId(), user.getEmail(), user.getRole().name());
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
        }
        if (!passwordMatches) {
            recordFailedAttempt(user, now);
            recordFailure(user.getId(), user.getEmail(), user.getRole().name());
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        user.setUpdatedAt(now);
        userRepository.save(user);

        String token = jwtTokenService.generateToken(user.getId(), user.getRole().name());
        auditService.record(
                AuditAction.LOGIN_SUCCESS,
                user.getId(),
                user.getEmail(),
                user.getRole().name(),
                "USER",
                user.getId().toString(),
                Map.of("role", user.getRole().name()));

        return new LoginResponse(
                token,
                "Bearer",
                jwtProperties.getExpiryMinutes() * 60L,
                new LoginResponse.UserSummary(
                        user.getId(),
                        user.getName(),
                        user.getEmail(),
                        user.getRole().name()));
    }

    /**
     * Returns the current authenticated user summary, including {@code customerId} for customers or {@code null} for admins.
     */
    @Transactional(readOnly = true)
    public CurrentUserResponse currentUser(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED, "Authentication is required."));

        UUID customerId = user.getRole() == UserRole.CUSTOMER
                ? customerQueryService.findCustomerIdByUserId(user.getId()).orElse(null)
                : null;

        return new CurrentUserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole().name(),
                customerId);
    }

    private void recordFailedAttempt(User user, Instant now) {
        int baseAttempts = (user.getLockedUntil() != null && !user.getLockedUntil().isAfter(now))
                ? 0
                : user.getFailedLoginAttempts();
        int nextAttempts = baseAttempts + 1;
        user.setFailedLoginAttempts(nextAttempts);
        user.setUpdatedAt(now);

        if (nextAttempts >= MAX_FAILED_ATTEMPTS) {
            Instant lockedUntil = now.plus(LOCK_DURATION);
            user.setLockedUntil(lockedUntil);
            userRepository.save(user);
            auditService.record(AuditCommand.system(
                    AuditAction.ACCOUNT_LOCKED,
                    "USER",
                    user.getId().toString(),
                    Map.of("email", user.getEmail(), "lockedUntil", lockedUntil.toString())));
        } else {
            user.setLockedUntil(null);
            userRepository.save(user);
        }
    }

    private void recordFailure(UUID userId, String email, String role) {
        auditService.recordInNewTransaction(new AuditCommand(
                AuditAction.LOGIN_FAILURE,
                userId,
                email,
                role,
                "USER",
                userId != null ? userId.toString() : null,
                Map.of("reason", "INVALID_CREDENTIALS")));
    }
}
