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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

    @Mock
    private UserRepository userRepository;

    @Mock
    private CustomerQueryService customerQueryService;

    @Mock
    private JwtTokenService jwtTokenService;

    @Mock
    private AuditService auditService;

    private PasswordEncoder passwordEncoder;
    private JwtProperties jwtProperties;
    private LoginService loginService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        jwtProperties = new JwtProperties();
        jwtProperties.setSecret("0123456789abcdef0123456789abcdef");
        jwtProperties.setExpiryMinutes(60);
        loginService = new LoginService(
                userRepository,
                customerQueryService,
                passwordEncoder,
                jwtTokenService,
                jwtProperties,
                auditService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void loginSuccessUpdatesLastLoginAtIssuesTokenAndAudits() {
        UUID userId = UUID.randomUUID();
        User user = new User(
                userId,
                "Asha R",
                "asha@example.com",
                passwordEncoder.encode("Secret123"),
                UserRole.CUSTOMER,
                true,
                NOW.minusSeconds(3600));
        when(userRepository.findByEmailIgnoreCase("asha@example.com")).thenReturn(Optional.of(user));
        when(jwtTokenService.generateToken(userId, "CUSTOMER")).thenReturn("jwt-token");

        LoginResponse response = loginService.login(new LoginRequest("  ASHA@example.com ", "Secret123"));

        assertThat(response.accessToken()).isEqualTo("jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(3600);
        assertThat(response.user().id()).isEqualTo(userId);
        assertThat(user.getLastLoginAt()).isEqualTo(NOW);
        verify(userRepository).save(user);
        verify(auditService).record(
                eq(AuditAction.LOGIN_SUCCESS),
                eq(userId),
                eq("asha@example.com"),
                eq("CUSTOMER"),
                eq("USER"),
                eq(userId.toString()),
                any());
    }

    @Test
    void unknownEmailWrongPasswordAndDisabledUserProduceIdenticalErrorAndAuditFailure() {
        UUID userId = UUID.randomUUID();
        User activeUser = new User(
                userId,
                "Asha R",
                "asha@example.com",
                passwordEncoder.encode("Secret123"),
                UserRole.CUSTOMER,
                true,
                NOW);
        User disabledUser = new User(
                userId,
                "Disabled",
                "disabled@example.com",
                passwordEncoder.encode("Secret123"),
                UserRole.CUSTOMER,
                false,
                NOW);

        when(userRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("asha@example.com")).thenReturn(Optional.of(activeUser));
        when(userRepository.findByEmailIgnoreCase("disabled@example.com")).thenReturn(Optional.of(disabledUser));

        assertThatThrownBy(() -> loginService.login(new LoginRequest("missing@example.com", "Wrong123")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
                    assertThat(apiEx.getMessage()).isEqualTo("Invalid email or password.");
                });

        assertThatThrownBy(() -> loginService.login(new LoginRequest("asha@example.com", "Wrong123")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
                    assertThat(apiEx.getMessage()).isEqualTo("Invalid email or password.");
                });

        assertThatThrownBy(() -> loginService.login(new LoginRequest("disabled@example.com", "Secret123")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
                    assertThat(apiEx.getMessage()).isEqualTo("Invalid email or password.");
                });

        ArgumentCaptor<AuditCommand> captor = ArgumentCaptor.forClass(AuditCommand.class);
        verify(auditService, org.mockito.Mockito.times(3)).recordInNewTransaction(captor.capture());
        assertThat(captor.getAllValues()).allMatch(c -> c.action() == AuditAction.LOGIN_FAILURE);
    }

    @Test
    void currentUserReturnsCustomerIdForCustomerAndNullForAdmin() {
        UUID custUserId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        User customer = new User(custUserId, "Asha", "asha@example.com", "hash", UserRole.CUSTOMER, true, NOW);
        when(userRepository.findById(custUserId)).thenReturn(Optional.of(customer));
        when(customerQueryService.findCustomerIdByUserId(custUserId)).thenReturn(Optional.of(customerId));

        CurrentUserResponse custMe = loginService.currentUser(custUserId);
        assertThat(custMe.customerId()).isEqualTo(customerId);
        assertThat(custMe.role()).isEqualTo("CUSTOMER");

        UUID adminUserId = UUID.randomUUID();
        User admin = new User(adminUserId, "Admin", "admin@example.com", "hash", UserRole.ADMIN, true, NOW);
        when(userRepository.findById(adminUserId)).thenReturn(Optional.of(admin));

        CurrentUserResponse adminMe = loginService.currentUser(adminUserId);
        assertThat(adminMe.customerId()).isNull();
        assertThat(adminMe.role()).isEqualTo("ADMIN");
    }

    @Test
    void fifthFailureLocksAccountAndSixthAttemptThrows429EvenWithRightPassword() {
        UUID userId = UUID.randomUUID();
        User user = new User(
                userId,
                "Asha",
                "asha@example.com",
                passwordEncoder.encode("Secret123"),
                UserRole.CUSTOMER,
                true,
                NOW);
        user.setFailedLoginAttempts(4);
        when(userRepository.findByEmailIgnoreCase("asha@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> loginService.login(new LoginRequest("asha@example.com", "Wrong123")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        assertThat(user.getFailedLoginAttempts()).isEqualTo(5);
        assertThat(user.getLockedUntil()).isEqualTo(NOW.plusSeconds(900));

        assertThatThrownBy(() -> loginService.login(new LoginRequest("asha@example.com", "Secret123")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.ACCOUNT_LOCKED);
    }
}
