package com.frauddetection.transaction;

import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.dto.RegisterRequest;
import com.frauddetection.auth.dto.RegisterResponse;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.auth.service.RegistrationService;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerTransactionControllerIT extends AbstractIntegrationTest {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private CustomerQueryService customerQueryService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void createsManualTransactionAndIgnoresClientSuppliedServerFields() throws Exception {
        RegisterResponse user = registrationService.register(
                new RegisterRequest("Divya M", "divya.manual@example.com", "Secret123", "Chennai"));
        UUID ownCustomerId = customerQueryService.findCustomerIdByUserId(user.id()).orElseThrow();
        String customerToken = jwtHelper.tokenForCustomer(user.id());

        String spoofedBody = """
                {
                  "customerId": "%s",
                  "transactionTimestamp": "2020-01-01T00:00:00Z",
                  "status": "BLOCKED",
                  "riskScore": 99,
                  "amount": 1250.50,
                  "merchantName": "Grocery Mart",
                  "transactionType": "UPI",
                  "location": "chennai"
                }
                """.formatted(UUID.randomUUID());

        mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(spoofedBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(ownCustomerId.toString()))
                .andExpect(jsonPath("$.transactionTimestamp").value(mutableClock.instant().toString()))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.riskScore").value(0))
                .andExpect(jsonPath("$.riskClassification").value("NORMAL"))
                .andExpect(jsonPath("$.source").value("MANUAL"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.location").value("Chennai"))
                .andExpect(jsonPath("$.alertId").value((Object) null));
    }

    @Test
    void rejectsInvalidInputsWithValidationError() throws Exception {
        RegisterResponse user = registrationService.register(
                new RegisterRequest("Neha R", "neha.val@example.com", "Secret123", "Mumbai"));
        String customerToken = jwtHelper.tokenForCustomer(user.id());

        String[] invalidBodies = {
                "{\"amount\":0.00,\"merchantName\":\"Shop\",\"transactionType\":\"UPI\",\"location\":\"Mumbai\"}",
                "{\"amount\":10000000.01,\"merchantName\":\"Shop\",\"transactionType\":\"UPI\",\"location\":\"Mumbai\"}",
                "{\"amount\":10.123,\"merchantName\":\"Shop\",\"transactionType\":\"UPI\",\"location\":\"Mumbai\"}",
                "{\"amount\":100.00,\"merchantName\":\"   \",\"transactionType\":\"UPI\",\"location\":\"Mumbai\"}",
                "{\"amount\":100.00,\"merchantName\":\"" + "A".repeat(121) + "\",\"transactionType\":\"UPI\",\"location\":\"Mumbai\"}",
                "{\"amount\":100.00,\"merchantName\":\"Bad\\u0007Name\",\"transactionType\":\"UPI\",\"location\":\"Mumbai\"}",
                "{\"amount\":100.00,\"merchantName\":\"Shop\",\"transactionType\":\"UPI\",\"location\":\"Atlantis\"}",
                "{\"amount\":100.00,\"merchantName\":\"Shop\",\"location\":\"Mumbai\"}"
        };

        for (String body : invalidBodies) {
            mockMvc.perform(post("/api/v1/customer/transactions")
                            .header("Authorization", "Bearer " + customerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
    }

    @Test
    void adminGets403AndAnonymousGets401() throws Exception {
        User admin = new User(
                UUID.randomUUID(),
                "Admin",
                "admin.txn@example.com",
                passwordEncoder.encode("AdminPass123"),
                UserRole.ADMIN,
                true,
                Instant.now());
        userRepository.save(admin);
        String adminToken = jwtHelper.tokenForAdmin(admin.getId());

        String validBody = "{\"amount\":500.00,\"merchantName\":\"Shop\",\"transactionType\":\"CARD\",\"location\":\"Delhi\"}";

        mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(post("/api/v1/customer/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}
