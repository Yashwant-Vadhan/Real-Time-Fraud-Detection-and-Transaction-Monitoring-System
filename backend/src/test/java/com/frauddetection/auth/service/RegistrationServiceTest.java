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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private CustomerProvisioningService customerProvisioningService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuditService auditService;

    private RegistrationService service;
    private Instant fixedNow;

    @BeforeEach
    void setUp() {
        LocationsProperties locations = new LocationsProperties();
        locations.setAllowed(List.of("Chennai", "Mumbai"));
        fixedNow = Instant.parse("2026-12-04T10:00:00Z");
        service = new RegistrationService(
                userRepository,
                customerProvisioningService,
                passwordEncoder,
                auditService,
                locations,
                Clock.fixed(fixedNow, ZoneOffset.UTC));
    }

    @Test
    void registersCustomerLowercasesEmailCreatesProfileAndAudits() {
        when(userRepository.existsByEmailIgnoreCase("alice@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Secret123")).thenReturn("$2a$04$hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(customerProvisioningService.createProfile(any(UUID.class), eq("Chennai"), eq(fixedNow)))
                .thenReturn(UUID.randomUUID());

        RegisterResponse response = service.register(
                new RegisterRequest("  Alice  ", "Alice@Example.COM ", "Secret123", "chennai"));

        assertThat(response.name()).isEqualTo("Alice");
        assertThat(response.email()).isEqualTo("alice@example.com");
        assertThat(response.role()).isEqualTo(UserRole.CUSTOMER.name());
        verify(auditService).record(
                eq(AuditAction.USER_REGISTERED),
                eq(response.id()),
                eq("alice@example.com"),
                eq("CUSTOMER"),
                eq("USER"),
                eq(response.id().toString()),
                any());
    }

    @Test
    void throwsConflictWhenEmailAlreadyRegistered() {
        when(userRepository.existsByEmailIgnoreCase("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(
                new RegisterRequest("Alice", "Alice@Example.com", "Secret123", "Chennai")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.EMAIL_ALREADY_REGISTERED);
    }
}
