package com.frauddetection.auth;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RegistrationAndLocationsIT extends AbstractIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerProfileRepository customerProfileRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void referenceLocationsReturnsAllSixteenAllowedLocationsWithoutAuth() throws Exception {
        mockMvc.perform(get("/api/v1/reference/locations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locations", hasSize(16)))
                .andExpect(jsonPath("$.locations", hasItem("Chennai")))
                .andExpect(jsonPath("$.locations", hasItem("New York")));
    }

    @Test
    void registersCustomerIgnoresClientRoleCreatesProfileAndAudits() throws Exception {
        String body = """
                {
                  "name": "Alice Kumar",
                  "email": "Alice.Kumar@Example.com",
                  "password": "Password123",
                  "registeredLocation": "Mumbai",
                  "role": "ADMIN"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Alice Kumar"))
                .andExpect(jsonPath("$.email").value("alice.kumar@example.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        var user = userRepository.findByEmailIgnoreCase("alice.kumar@example.com").orElseThrow();
        assertThat(user.getRole()).isEqualTo(UserRole.CUSTOMER);
        assertThat(customerProfileRepository.findByUserId(user.getId())).isPresent();
        assertThat(auditLogRepository.findAll())
                .anyMatch(a -> a.getAction() == AuditAction.USER_REGISTERED
                        && user.getId().equals(a.getActorUserId()));
    }

    @Test
    void rejectsCaseDifferingDuplicateEmailWith409() throws Exception {
        testData.insertUser(testData.user().name("Existing").email("existing@example.com").build());

        String body = """
                {
                  "name": "Duplicate",
                  "email": "EXISTING@example.com",
                  "password": "Password123",
                  "registeredLocation": "Chennai"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void rejectsWeakPasswordBadEmailAndUnknownLocationWith400() throws Exception {
        String body = """
                {
                  "name": "A",
                  "email": "not-an-email",
                  "password": "weak",
                  "registeredLocation": "Atlantis"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors").isArray());
    }
}
