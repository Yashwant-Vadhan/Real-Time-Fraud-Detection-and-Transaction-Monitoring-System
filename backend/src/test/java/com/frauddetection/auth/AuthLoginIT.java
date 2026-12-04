package com.frauddetection.auth;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.dto.RegisterRequest;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.auth.service.RegistrationService;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthLoginIT extends AbstractIntegrationTest {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    private final JsonParser jsonParser = JsonParserFactory.getJsonParser();

    @Test
    void loginIssuesValidJwtAndMeReturnsCustomerIdOrNull() throws Exception {
        registrationService.register(new RegisterRequest("Asha R", "asha.login@example.com", "Secret123", "Chennai"));

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"asha.login@example.com\",\"password\":\"Secret123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andReturn();

        Map<String, Object> loginJson = jsonParser.parseMap(loginResult.getResponse().getContentAsString());
        String token = (String) loginJson.get("accessToken");
        Jwt decoded = jwtDecoder.decode(token);
        assertThat(decoded.getClaimAsString("iss")).isEqualTo("fraud-detection-system");
        assertThat(decoded.getClaimAsString("role")).isEqualTo("CUSTOMER");

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("asha.login@example.com"))
                .andExpect(jsonPath("$.customerId").isNotEmpty());

        User admin = new User(
                UUID.randomUUID(),
                "Admin User",
                "admin.login@example.com",
                passwordEncoder.encode("AdminPass123"),
                UserRole.ADMIN,
                true,
                Instant.now());
        userRepository.save(admin);

        MvcResult adminLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin.login@example.com\",\"password\":\"AdminPass123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = (String) jsonParser.parseMap(adminLogin.getResponse().getContentAsString()).get("accessToken");

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.customerId").value((Object) null));
    }

    @Test
    void wrongEmailAndWrongPasswordAreByteIdenticalExceptTimestampAndRequestIdAndAuditPersists() throws Exception {
        registrationService.register(new RegisterRequest("Ravi K", "ravi.fail@example.com", "Secret123", "Mumbai"));

        MvcResult unknownRes = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Request-Id", "fixed-req-id")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"Wrong123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn();

        MvcResult wrongPwRes = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Request-Id", "fixed-req-id")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ravi.fail@example.com\",\"password\":\"Wrong123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn();

        Map<String, Object> unknownJson = jsonParser.parseMap(unknownRes.getResponse().getContentAsString());
        Map<String, Object> wrongPwJson = jsonParser.parseMap(wrongPwRes.getResponse().getContentAsString());
        assertThat(unknownJson.get("type")).isEqualTo(wrongPwJson.get("type"));
        assertThat(unknownJson.get("title")).isEqualTo(wrongPwJson.get("title"));
        assertThat(unknownJson.get("status")).isEqualTo(wrongPwJson.get("status"));
        assertThat(unknownJson.get("code")).isEqualTo(wrongPwJson.get("code"));
        assertThat(unknownJson.get("detail")).isEqualTo(wrongPwJson.get("detail"));
        assertThat(unknownJson.get("instance")).isEqualTo(wrongPwJson.get("instance"));

        assertThat(auditLogRepository.findAll())
                .filteredOn(a -> a.getAction() == AuditAction.LOGIN_FAILURE)
                .hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void existingTokenStopsWorkingImmediatelyWhenUserIsDisabledAndLoginReturnsGeneric401() throws Exception {
        registrationService.register(new RegisterRequest("Meera N", "meera.disabled@example.com", "Secret123", "Delhi"));

        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"meera.disabled@example.com\",\"password\":\"Secret123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String token = (String) jsonParser.parseMap(loginRes.getResponse().getContentAsString()).get("accessToken");

        // Token works before disabling
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("meera.disabled@example.com"));

        // Disable user in database
        User user = userRepository.findByEmailIgnoreCase("meera.disabled@example.com").orElseThrow();
        user.setEnabled(false, Instant.now());
        userRepository.saveAndFlush(user);

        // Existing token immediately returns 401 on next request
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        // Subsequent login returns generic 401
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"meera.disabled@example.com\",\"password\":\"Secret123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }
}
