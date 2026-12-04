package com.frauddetection.auth;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.auth.service.AdminBootstrapService;
import com.frauddetection.auth.service.BootstrapAdminProperties;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class AdminBootstrapIT extends AbstractIntegrationTest {

    @Autowired
    private AdminBootstrapService adminBootstrapService;

    @Autowired
    private BootstrapAdminProperties properties;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void bootstrapsAdminIdempotentlyAndAuditsOnce() {
        properties.setEmail("bootstrap.admin@example.com");
        properties.setPassword("AdminPass123");
        properties.setName("Bootstrap Admin");
        try {
            adminBootstrapService.bootstrapIfNeeded();
            adminBootstrapService.bootstrapIfNeeded();

            assertThat(userRepository.existsByRole(UserRole.ADMIN)).isTrue();
            assertThat(userRepository.findByEmailIgnoreCase("bootstrap.admin@example.com")).isPresent();
            assertThat(auditLogRepository.findAll())
                    .filteredOn(a -> a.getAction() == AuditAction.ADMIN_BOOTSTRAPPED)
                    .hasSize(1);
        } finally {
            properties.setEmail(null);
            properties.setPassword(null);
            properties.setName(null);
        }
    }
}
