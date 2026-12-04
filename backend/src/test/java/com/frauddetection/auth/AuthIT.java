package com.frauddetection.auth;

import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.auth.service.AdminBootstrapService;
import com.frauddetection.auth.service.BootstrapAdminProperties;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end authentication integration tests (T1-019): registration, role-injection defense,
 * password policy, login, /auth/me, disabled-user handling, and admin bootstrap.
 */
class AuthIT extends AbstractIntegrationTest {

    private final JsonParser jsonParser = JsonParserFactory.getJsonParser();

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuditService auditService;

    @Test
    void roleInjectionOnRegisterIsIgnoredAndNeverGrantsAdminAccess() throws Exception {
        String maliciousPayload = """
                {
                  "name": "Mallory Attacker",
                  "email": "Mallory@Example.Test",
                  "password": "ValidPassword1",
                  "registeredLocation": "Bengaluru",
                  "role": "ADMIN",
                  "enabled": false,
                  "id": "00000000-0000-0000-0000-000000000001"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(maliciousPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Mallory Attacker"))
                .andExpect(jsonPath("$.email").value("mallory@example.test"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        Map<String, Object> dbUser = jdbcTemplate.queryForMap(
                "SELECT role, enabled, password_hash FROM users WHERE lower(email) = 'mallory@example.test'");
        assertThat(dbUser.get("role")).isEqualTo("CUSTOMER");
        assertThat(dbUser.get("enabled")).isEqualTo(Boolean.TRUE);
        String storedHash = (String) dbUser.get("password_hash");
        assertThat(storedHash).startsWith("$2").doesNotContain("ValidPassword1");

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mallory@example.test\",\"password\":\"ValidPassword1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andReturn();

        String token = extractAccessToken(loginResult);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.customerId").isNotEmpty());

        mockMvc.perform(get("/api/v1/admin/transactions")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void registerEnforcesCaseInsensitiveUniqueEmailPasswordPolicyAndAllowedLocation() throws Exception {
        String validPayload = """
                {"name":"Asha R","email":"Asha.Unique@Example.Test","password":"Password1","registeredLocation":"Chennai"}
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isCreated());

        String duplicateCasePayload = """
                {"name":"Asha Dup","email":"asha.unique@example.test","password":"Password1","registeredLocation":"Chennai"}
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicateCasePayload))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));

        String weakPasswordPayload = """
                {"name":"Weak User","email":"weak@example.test","password":"nodigits","registeredLocation":"Chennai"}
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(weakPasswordPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors").isArray());

        String oversizedPassword = "A1" + "a".repeat(71);
        String over72BytesPayload = String.format(
                "{\"name\":\"Long Pw\",\"email\":\"longpw@example.test\",\"password\":\"%s\",\"registeredLocation\":\"Chennai\"}",
                oversizedPassword);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(over72BytesPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        String invalidLocationPayload = """
                {"name":"Bad Loc","email":"badloc@example.test","password":"Password1","registeredLocation":"Atlantis"}
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidLocationPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void loginRejectsUnknownWrongPasswordAndDisabledAccountsWithIdentical401() throws Exception {
        testData.insertCustomer(testData.user()
                .email("active.user@example.test")
                .rawPassword("GoodPass1")
                .enabled(true)
                .build());
        testData.insertCustomer(testData.user()
                .email("disabled.user@example.test")
                .rawPassword("GoodPass1")
                .enabled(false)
                .build());

        Map<String, Object> unknownBody = performFailedLogin("missing.user@example.test", "GoodPass1");
        Map<String, Object> wrongPwBody = performFailedLogin("active.user@example.test", "WrongPass9");
        Map<String, Object> disabledBody = performFailedLogin("disabled.user@example.test", "GoodPass1");

        assertThat(unknownBody.get("code")).isEqualTo("INVALID_CREDENTIALS");
        assertThat(wrongPwBody.get("code")).isEqualTo("INVALID_CREDENTIALS");
        assertThat(disabledBody.get("code")).isEqualTo("INVALID_CREDENTIALS");
        assertThat(wrongPwBody.get("detail")).isEqualTo(unknownBody.get("detail"));
        assertThat(disabledBody.get("detail")).isEqualTo(unknownBody.get("detail"));
    }

    @Test
    void bootstrappedAdminIsCreatedIdempotentlyAndCanAuthenticate() throws Exception {
        BootstrapAdminProperties props = new BootstrapAdminProperties();
        props.setEmail("Bootstrap.Admin@Example.Test");
        props.setPassword("BootAdminPass1");
        props.setName("Primary Fraud Admin");

        AdminBootstrapService bootstrapService = new AdminBootstrapService(
                userRepository, passwordEncoder, auditService, props, clock);

        bootstrapService.bootstrapIfNeeded();
        bootstrapService.bootstrapIfNeeded();

        Integer adminCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM users WHERE role = 'ADMIN'", Integer.class);
        assertThat(adminCount).isEqualTo(1);

        Integer bootstrapAuditCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM audit_logs WHERE action = 'ADMIN_BOOTSTRAPPED'", Integer.class);
        assertThat(bootstrapAuditCount).isEqualTo(1);

        MvcResult adminLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bootstrap.admin@example.test\",\"password\":\"BootAdminPass1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andReturn();

        String adminToken = extractAccessToken(adminLogin);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("bootstrap.admin@example.test"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.customerId").value((Object) null));
    }

    @Test
    void customerProfileReturnsAuthenticatedCustomerReadOnlyDetails() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Meera Nair")
                .email("meera.profile@example.test")
                .rawPassword("MeeraPass1")
                .registeredLocation("Kochi")
                .build());

        String token = jwtHelper.tokenForCustomer(customer.userId());

        mockMvc.perform(get("/api/v1/customer/profile")
                        .header("Authorization", jwtHelper.bearerHeader(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value(customer.customerId().toString()))
                .andExpect(jsonPath("$.name").value("Meera Nair"))
                .andExpect(jsonPath("$.email").value("meera.profile@example.test"))
                .andExpect(jsonPath("$.registeredLocation").value("Kochi"))
                .andExpect(jsonPath("$.memberSince").isNotEmpty());
    }

    private Map<String, Object> performFailedLogin(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"%s\"}", email, password)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn();
        return jsonParser.parseMap(result.getResponse().getContentAsString());
    }

    private String extractAccessToken(MvcResult result) throws Exception {
        return (String) jsonParser.parseMap(result.getResponse().getContentAsString()).get("accessToken");
    }
}
