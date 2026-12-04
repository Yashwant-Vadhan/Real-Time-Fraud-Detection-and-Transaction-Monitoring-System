package com.frauddetection.auth;

import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RBAC, JWT validation, public route, security header, and CORS integration tests (T1-019).
 */
class RbacIT extends AbstractIntegrationTest {

    private static final String WRONG_SIGNING_SECRET =
            "completely-different-signing-key-at-least-32-bytes-long-for-rbac-test";

    private final JsonParser jsonParser = JsonParserFactory.getJsonParser();

    @Test
    void publicEndpointsWorkWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());

        mockMvc.perform(get("/api/v1/reference/locations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locations", hasItem("Chennai")))
                .andExpect(jsonPath("$.locations", hasItem("Mumbai")))
                .andExpect(jsonPath("$.locations", hasItem("Dubai")));
    }

    @Test
    void unauthenticatedRequestsToProtectedRoutesReturn401ProblemJson() throws Exception {
        for (String path : new String[]{
                "/api/v1/auth/me",
                "/api/v1/customer/profile",
                "/api/v1/admin/transactions",
                "/api/v1/admin/rules"
        }) {
            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }
    }

    @Test
    void expiredTokensReturn401() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("expiring.user@example.test")
                .rawPassword("ExpirePass1")
                .build());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"expiring.user@example.test\",\"password\":\"ExpirePass1\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String issuedToken = (String) jsonParser.parseMap(
                loginResult.getResponse().getContentAsString()).get("accessToken");

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + issuedToken))
                .andExpect(status().isOk());

        // Advance past 60-minute expiry plus Spring Security's default 60-second clock skew
        mutableClock.advanceMinutes(62);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + issuedToken))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/customer/profile")
                        .header("Authorization", "Bearer " + issuedToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        Instant now = clock.instant();
        String preExpired = jwtHelper.token(
                customer.userId(), "CUSTOMER", now.minus(Duration.ofHours(3)), now.minus(Duration.ofMinutes(5)));
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", jwtHelper.bearerHeader(preExpired)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void tamperedWrongSecretAndMalformedTokensReturn401() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());
        String validToken = jwtHelper.tokenForCustomer(customer.userId());

        String[] parts = validToken.split("\\.");
        char lastChar = parts[2].charAt(parts[2].length() - 1);
        char alteredChar = lastChar == 'A' ? 'B' : 'A';
        String tamperedToken = parts[0] + "." + parts[1] + "."
                + parts[2].substring(0, parts[2].length() - 1) + alteredChar;

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        String wrongSecretToken = jwtHelper.tokenWithDifferentSecret(
                customer.userId(), "CUSTOMER", WRONG_SIGNING_SECRET);
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", jwtHelper.bearerHeader(wrongSecretToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer not-a-valid-jwt-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void wrongIssuerTokenReturns401() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());
        String wrongIssuerToken = jwtHelper.tokenWithIssuer(
                customer.userId(), "CUSTOMER", "untrusted-external-issuer");

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", jwtHelper.bearerHeader(wrongIssuerToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/customer/profile")
                        .header("Authorization", jwtHelper.bearerHeader(wrongIssuerToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void customerTokenOnAdminRoutesReturns403AndAdminTokenOnCustomerRoutesReturns403() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());
        UUID adminId = testData.insertUser(testData.user().admin().build());

        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        for (String adminPath : new String[]{
                "/api/v1/admin/transactions",
                "/api/v1/admin/alerts",
                "/api/v1/admin/rules",
                "/api/v1/admin/customers"
        }) {
            mockMvc.perform(get(adminPath).header("Authorization", customerHeader))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        mockMvc.perform(get("/api/v1/customer/profile").header("Authorization", customerHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value(customer.customerId().toString()));

        mockMvc.perform(get("/api/v1/customer/profile").header("Authorization", adminHeader))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void enforcesSecurityHeadersAndExactOriginCors() throws Exception {
        mockMvc.perform(get("/api/v1/reference/locations")
                        .header("X-Request-Id", "rbac-hdr-001"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-Id", "rbac-hdr-001"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));

        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type, X-Request-Id"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "https://evil-origin.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
