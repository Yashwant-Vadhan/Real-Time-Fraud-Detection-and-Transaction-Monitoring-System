package com.frauddetection.common.security;

import com.frauddetection.common.config.ClockConfig;
import com.frauddetection.common.config.SecurityConfig;
import com.frauddetection.common.exception.GlobalExceptionHandler;
import com.frauddetection.common.web.RequestIdFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = SecurityConfigTest.TestWebConfig.class)
@TestPropertySource(properties = {
        "app.jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
        "app.jwt.expiry-minutes=60",
        "app.security.bcrypt-strength=4",
        "app.cors.allowed-origins=http://localhost:5173"
})
class SecurityConfigTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private RequestIdFilter requestIdFilter;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(requestIdFilter)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Configuration
    @EnableWebMvc
    @Import({
            SecurityConfig.class,
            JwtTokenService.class,
            ProblemAuthenticationEntryPoint.class,
            ProblemAccessDeniedHandler.class,
            GlobalExceptionHandler.class,
            RequestIdFilter.class,
            ClockConfig.class,
            DummyRoutesController.class
    })
    static class TestWebConfig {
        @Bean
        ActiveUserLookup activeUserLookup() {
            return userId -> !DISABLED_USER_ID.equals(userId);
        }
    }

    private static final UUID DISABLED_USER_ID = UUID.fromString("00000000-0000-0000-0000-00000000dead");

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void publicRoutesAreAccessibleWithoutTokenAndCsrfIsDisabled() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/login"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/reference/locations"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    @Test
    void anonymousGets401ProblemJsonOnProtectedRoutes() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/customer/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/admin/analytics/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void roleBasedAuthorizationEnforcesCustomerAndAdminRoutes() throws Exception {
        String customerToken = jwtTokenService.generateToken(UUID.randomUUID(), "CUSTOMER");
        String adminToken = jwtTokenService.generateToken(UUID.randomUUID(), "ADMIN");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/customer/profile").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/analytics/summary").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/analytics/summary").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/customer/profile").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void corsAllowsConfiguredOriginAndRejectsUnlistedOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    void passwordEncoderUsesConfiguredBcryptStrength() {
        String encoded = passwordEncoder.encode("TestPass123");
        assertThat(encoded).startsWith("$2a$04$");
        assertThat(passwordEncoder.matches("TestPass123", encoded)).isTrue();
    }

    @Test
    void disabledUserTokenIsRejectedWith401() throws Exception {
        String disabledToken = jwtTokenService.generateToken(DISABLED_USER_ID, "CUSTOMER");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + disabledToken))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @RestController
    static class DummyRoutesController {

        @PostMapping("/api/v1/auth/register")
        String register() {
            return "ok";
        }

        @PostMapping("/api/v1/auth/login")
        String login() {
            return "ok";
        }

        @GetMapping("/api/v1/reference/locations")
        String locations() {
            return "ok";
        }

        @GetMapping("/api/v1/auth/me")
        String me() {
            return "ok";
        }

        @GetMapping("/api/v1/customer/profile")
        String customerProfile() {
            return "ok";
        }

        @GetMapping("/api/v1/admin/analytics/summary")
        String adminSummary() {
            return "ok";
        }
    }
}
