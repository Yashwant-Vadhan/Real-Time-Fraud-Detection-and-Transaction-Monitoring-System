package com.frauddetection.auth.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditCommand;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.dto.PasswordPolicyValidator;
import com.frauddetection.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@EnableConfigurationProperties(BootstrapAdminProperties.class)
public class AdminBootstrapService {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapService.class);
    private static final PasswordPolicyValidator PASSWORD_POLICY = new PasswordPolicyValidator();

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final BootstrapAdminProperties properties;
    private final Clock clock;

    public AdminBootstrapService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            BootstrapAdminProperties properties,
            Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Bootstraps an initial ADMIN user from environment properties when no ADMIN exists.
     */
    @Transactional
    public void bootstrapIfNeeded() {
        if (userRepository.existsByRole(UserRole.ADMIN)) {
            return;
        }
        String rawEmail = properties.getEmail();
        String rawPassword = properties.getPassword();
        if (!isValidEmail(rawEmail) || !PASSWORD_POLICY.isValid(rawPassword, null)) {
            log.warn("Admin bootstrap skipped reason=missing_or_invalid_credentials");
            return;
        }
        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            log.warn("Admin bootstrap skipped reason=email_already_in_use");
            return;
        }

        String rawName = properties.getName();
        String name = (rawName != null && rawName.trim().length() >= 2 && rawName.trim().length() <= 100)
                ? rawName.trim()
                : "System Administrator";

        Instant now = clock.instant();
        User admin = new User(
                UUID.randomUUID(),
                name,
                normalizedEmail,
                passwordEncoder.encode(rawPassword),
                UserRole.ADMIN,
                true,
                now);
        userRepository.save(admin);

        auditService.record(AuditCommand.system(
                AuditAction.ADMIN_BOOTSTRAPPED,
                "USER",
                admin.getId().toString(),
                Map.of("email", normalizedEmail)));
        log.info("Admin bootstrap completed userId={}", admin.getId());
    }

    private static boolean isValidEmail(String email) {
        if (email == null) {
            return false;
        }
        String trimmed = email.trim();
        if (trimmed.isEmpty() || trimmed.length() > 254) {
            return false;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.isWhitespace(trimmed.charAt(i))) {
                return false;
            }
        }
        int at = trimmed.indexOf('@');
        if (at <= 0 || at != trimmed.lastIndexOf('@') || at == trimmed.length() - 1) {
            return false;
        }
        String domain = trimmed.substring(at + 1);
        int dot = domain.indexOf('.');
        return dot > 0 && dot < domain.length() - 1 && !domain.contains("..");
    }
}
