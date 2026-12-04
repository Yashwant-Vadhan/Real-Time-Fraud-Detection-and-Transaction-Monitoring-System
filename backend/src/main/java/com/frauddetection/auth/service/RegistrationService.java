package com.frauddetection.auth.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.dto.RegisterRequest;
import com.frauddetection.auth.dto.RegisterResponse;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.common.config.LocationsProperties;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerProvisioningService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class RegistrationService {

    private final UserRepository userRepository;
    private final CustomerProvisioningService customerProvisioningService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final LocationsProperties locationsProperties;
    private final Clock clock;

    public RegistrationService(
            UserRepository userRepository,
            CustomerProvisioningService customerProvisioningService,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            LocationsProperties locationsProperties,
            Clock clock) {
        this.userRepository = userRepository;
        this.customerProvisioningService = customerProvisioningService;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.locationsProperties = locationsProperties;
        this.clock = clock;
    }

    /**
     * Registers a new CUSTOMER user, creates their customer profile, and records USER_REGISTERED audit.
     */
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_REGISTERED, "Email is already registered.");
        }

        String canonicalLocation = locationsProperties.findCanonical(request.registeredLocation());
        if (canonicalLocation == null) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Unknown registeredLocation.");
        }

        Instant now = clock.instant();
        String passwordHash = passwordEncoder.encode(request.password());
        User user = new User(
                UUID.randomUUID(),
                request.name().trim(),
                normalizedEmail,
                passwordHash,
                UserRole.CUSTOMER,
                true,
                now);
        userRepository.save(user);

        customerProvisioningService.createProfile(user.getId(), canonicalLocation, now);
        auditService.record(
                AuditAction.USER_REGISTERED,
                user.getId(),
                normalizedEmail,
                UserRole.CUSTOMER.name(),
                "USER",
                user.getId().toString(),
                Map.of("email", normalizedEmail));

        return new RegisterResponse(user.getId(), user.getName(), user.getEmail(), user.getRole().name());
    }
}
