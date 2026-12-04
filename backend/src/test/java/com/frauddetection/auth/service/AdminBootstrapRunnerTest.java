package com.frauddetection.auth.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditCommand;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class AdminBootstrapRunnerTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuditService auditService;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC);

    @Test
    void createsAdminOnceAndNeverLogsPassword(CapturedOutput output) {
        BootstrapAdminProperties props = new BootstrapAdminProperties();
        props.setEmail("Admin@Fraud.Local");
        props.setPassword("SuperSecret123");
        props.setName("Root Admin");

        when(userRepository.existsByRole(UserRole.ADMIN)).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("admin@fraud.local")).thenReturn(false);
        when(passwordEncoder.encode("SuperSecret123")).thenReturn("$2a$04$hash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                new AdminBootstrapService(userRepository, passwordEncoder, auditService, props, clock));
        runner.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(userCaptor.getValue().getEmail()).isEqualTo("admin@fraud.local");

        ArgumentCaptor<AuditCommand> auditCaptor = ArgumentCaptor.forClass(AuditCommand.class);
        verify(auditService).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().action()).isEqualTo(AuditAction.ADMIN_BOOTSTRAPPED);

        assertThat(output.getAll()).doesNotContain("SuperSecret123");
    }

    @Test
    void skipsWhenAdminAlreadyExists(CapturedOutput output) {
        BootstrapAdminProperties props = new BootstrapAdminProperties();
        props.setEmail("admin@fraud.local");
        props.setPassword("SuperSecret123");

        when(userRepository.existsByRole(UserRole.ADMIN)).thenReturn(true);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                new AdminBootstrapService(userRepository, passwordEncoder, auditService, props, clock));
        runner.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
        verify(auditService, never()).record(any());
        assertThat(output.getAll()).doesNotContain("SuperSecret123");
    }

    @Test
    void warnsWithoutLoggingPasswordWhenCredentialsWeakOrMissing(CapturedOutput output) {
        BootstrapAdminProperties props = new BootstrapAdminProperties();
        props.setEmail("admin@fraud.local");
        props.setPassword("weak");

        when(userRepository.existsByRole(UserRole.ADMIN)).thenReturn(false);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                new AdminBootstrapService(userRepository, passwordEncoder, auditService, props, clock));
        runner.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
        verify(auditService, never()).record(any());
        assertThat(output.getAll()).contains("Admin bootstrap skipped");
        assertThat(output.getAll()).doesNotContain("weak");
    }
}
