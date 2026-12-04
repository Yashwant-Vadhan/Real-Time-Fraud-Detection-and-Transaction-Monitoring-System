package com.frauddetection.customer;

import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.dto.RegisterRequest;
import com.frauddetection.auth.dto.RegisterResponse;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.auth.service.RegistrationService;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerProfileIT extends AbstractIntegrationTest {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void customerGetsOwnProfileAdminGets403AndAnonymousGets401() throws Exception {
        RegisterResponse registered = registrationService.register(
                new RegisterRequest("Priya N", "priya.profile@example.com", "Secret123", "Bengaluru"));
        String customerToken = jwtHelper.tokenForCustomer(registered.id());

        mockMvc.perform(get("/api/v1/customer/profile")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Priya N"))
                .andExpect(jsonPath("$.email").value("priya.profile@example.com"))
                .andExpect(jsonPath("$.registeredLocation").value("Bengaluru"))
                .andExpect(jsonPath("$.memberSince").isNotEmpty());

        User admin = new User(
                UUID.randomUUID(),
                "Admin",
                "admin.profile@example.com",
                passwordEncoder.encode("AdminPass123"),
                UserRole.ADMIN,
                true,
                Instant.now());
        userRepository.save(admin);
        String adminToken = jwtHelper.tokenForAdmin(admin.getId());

        mockMvc.perform(get("/api/v1/customer/profile")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/customer/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}
