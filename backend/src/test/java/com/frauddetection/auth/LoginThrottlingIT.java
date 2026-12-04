package com.frauddetection.auth;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LoginThrottlingIT extends AbstractIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void locksAccountAfterFiveFailuresReturns429AndUnlocksAfterFifteenMinutes() throws Exception {
        var customer = testData.insertCustomer(testData.user()
                .email("locked@example.com")
                .rawPassword("Secret123")
                .build());

        String badBody = """
                {
                  "email": "locked@example.com",
                  "password": "WrongPassword1"
                }
                """;
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(badBody))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }

        String goodBody = """
                {
                  "email": "locked@example.com",
                  "password": "Secret123"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(goodBody))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));

        assertThat(auditLogRepository.findAll())
                .anyMatch(a -> a.getAction() == AuditAction.ACCOUNT_LOCKED
                        && customer.userId().toString().equals(a.getEntityId()));

        mutableClock.advanceMinutes(15);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(goodBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        var reloaded = userRepository.findById(customer.userId()).orElseThrow();
        assertThat(reloaded.getFailedLoginAttempts()).isZero();
        assertThat(reloaded.getLockedUntil()).isNull();
    }

    @Test
    void unknownEmailAlwaysReturns401EvenAfterManyAttempts() throws Exception {
        String unknownBody = """
                {
                  "email": "nobody@example.com",
                  "password": "WrongPassword1"
                }
                """;
        for (int i = 0; i < 7; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(unknownBody))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }
    }
}
