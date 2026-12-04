package com.frauddetection.audit;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.domain.AuditLog;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.auth.service.AdminBootstrapService;
import com.frauddetection.auth.service.BootstrapAdminProperties;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests verifying every implemented DESIGN §9 audit action writes a row
 * with expected actor, entity, sanitized details (no secrets), and queryability via D19 (T4-018).
 */
class AuditCoverageIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String SECRET_PASSWORD = "MySecretPass123!";

    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private com.frauddetection.audit.service.AuditService auditService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;
    @Autowired
    private AlertService alertService;

    @Test
    void userRegisteredWritesSanitizedAudit() throws Exception {
        String email = "reg.audit@example.test";
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "name": "Audit User",
                                  "email": "%s",
                                  "password": "%s",
                                  "registeredLocation": "Chennai"
                                }
                                """, email, SECRET_PASSWORD)))
                .andExpect(status().isCreated());

        AuditLog log = latestAudit(AuditAction.USER_REGISTERED, email);
        assertThat(log.getActorRole()).isEqualTo("CUSTOMER");
        assertThat(log.getEntityType()).isEqualTo("USER");
        assertNoSecrets(log);
    }

    @Test
    void loginSuccessWritesSanitizedAudit() throws Exception {
        String email = "loginsucc.audit@example.test";
        testData.insertCustomer(testData.user()
                .email(email)
                .rawPassword(SECRET_PASSWORD)
                .registeredLocation("Chennai")
                .build());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                { "email": "%s", "password": "%s" }
                                """, email, SECRET_PASSWORD)))
                .andExpect(status().isOk());

        AuditLog log = latestAudit(AuditAction.LOGIN_SUCCESS, email);
        assertThat(log.getActorRole()).isEqualTo("CUSTOMER");
        assertThat(log.getEntityType()).isEqualTo("USER");
        assertNoSecrets(log);
    }

    @Test
    void loginFailureWritesSanitizedAudit() throws Exception {
        String email = "loginfail.audit@example.test";
        testData.insertCustomer(testData.user()
                .email(email)
                .rawPassword(SECRET_PASSWORD)
                .registeredLocation("Chennai")
                .build());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                { "email": "%s", "password": "WrongPassword999!" }
                                """, email)))
                .andExpect(status().isUnauthorized());

        AuditLog log = latestAudit(AuditAction.LOGIN_FAILURE, email);
        assertThat(log.getEntityType()).isEqualTo("USER");
        assertNoSecrets(log);
    }

    @Test
    void accountLockedWritesSanitizedAuditOnFifthFailure() throws Exception {
        String email = "lock.audit@example.test";
        var customer = testData.insertCustomer(testData.user()
                .email(email)
                .rawPassword(SECRET_PASSWORD)
                .registeredLocation("Chennai")
                .build());

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(String.format("""
                                    { "email": "%s", "password": "WrongPassword999!" }
                                    """, email)))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                { "email": "%s", "password": "%s" }
                                """, email, SECRET_PASSWORD)))
                .andExpect(status().isTooManyRequests());

        AuditLog log = latestAuditByEntity(AuditAction.ACCOUNT_LOCKED, customer.userId().toString());
        assertThat(log.getEntityType()).isEqualTo("USER");
        assertNoSecrets(log);
    }

    @Test
    void adminBootstrappedWritesSanitizedAudit() {
        String email = "boot.audit@example.test";
        BootstrapAdminProperties props = new BootstrapAdminProperties();
        props.setEmail(email);
        props.setPassword(SECRET_PASSWORD);
        props.setName("Bootstrap Admin");
        new AdminBootstrapService(
                userRepository, passwordEncoder, auditService, props, Clock.systemUTC())
                .bootstrapIfNeeded();

        AuditLog log = auditLogRepository.findAll().stream()
                .filter(a -> a.getAction() == AuditAction.ADMIN_BOOTSTRAPPED
                        && a.getDetails() != null
                        && email.equals(a.getDetails().get("email")))
                .findFirst()
                .orElseThrow();
        assertThat(log.getActorRole()).isEqualTo("SYSTEM");
        assertThat(log.getEntityType()).isEqualTo("USER");
        assertNoSecrets(log);
    }

    @Test
    void alertCreatedWritesSanitizedAudit() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("alcrt.audit@example.test")
                .registeredLocation("Chennai")
                .build());
        String header = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        MvcResult res = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", header)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 60000.00,
                                  "merchantName": "Jewel Palace",
                                  "transactionType": "CARD",
                                  "location": "Delhi"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String alertId = OBJECT_MAPPER.readTree(res.getResponse().getContentAsString()).get("alertId").asString();

        AuditLog log = latestAuditByEntity(AuditAction.ALERT_CREATED, alertId);
        assertThat(log.getActorRole()).isEqualTo("SYSTEM");
        assertThat(log.getEntityType()).isEqualTo("ALERT");
        assertNoSecrets(log);
    }

    @Test
    void alertNoteAddedWritesSanitizedAudit() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().email("note.audit@example.test").build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("notecust.audit@example.test").registeredLocation("Chennai").build());
        FraudAlert alert = insertAlert(customer.customerId());

        mockMvc.perform(post("/api/v1/admin/alerts/{id}/notes", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "note": "Verified merchant receipt." }
                                """))
                .andExpect(status().isCreated());

        AuditLog log = latestAuditByEntity(AuditAction.ALERT_NOTE_ADDED, alert.getId().toString());
        assertThat(log.getActorRole()).isEqualTo("ADMIN");
        assertThat(log.getEntityType()).isEqualTo("ALERT");
        assertNoSecrets(log);
    }

    @Test
    void alertStatusChangedWritesSanitizedAudit() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().email("st.audit@example.test").build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("stcust.audit@example.test").registeredLocation("Chennai").build());
        FraudAlert alert = insertAlert(customer.customerId());

        mockMvc.perform(post("/api/v1/admin/alerts/{id}/status", alert.getId())
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "status": "CONFIRMED_FRAUD", "findings": "Confirmed unauthorized overseas spend." }
                                """))
                .andExpect(status().isOk());

        AuditLog log = latestAuditByEntity(AuditAction.ALERT_STATUS_CHANGED, alert.getId().toString());
        assertThat(log.getActorRole()).isEqualTo("ADMIN");
        assertThat(log.getEntityType()).isEqualTo("ALERT");
        assertNoSecrets(log);
    }

    @Test
    void ruleConfigUpdatedWritesSanitizedAudit() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().email("rule.audit@example.test").build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        mockMvc.perform(put("/api/v1/admin/rules/UNUSUAL_LOCATION")
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "enabled": true,
                                  "weight": 15,
                                  "params": { "lookbackDays": 120 },
                                  "version": 0
                                }
                                """))
                .andExpect(status().isOk());

        AuditLog log = latestAuditByEntity(AuditAction.RULE_CONFIG_UPDATED, "UNUSUAL_LOCATION");
        assertThat(log.getActorRole()).isEqualTo("ADMIN");
        assertThat(log.getEntityType()).isEqualTo("RULE");
        assertNoSecrets(log);
    }

    @Test
    void classificationThresholdsUpdatedWritesSanitizedAudit() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().email("thr.audit@example.test").build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        mockMvc.perform(put("/api/v1/admin/classification-thresholds")
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "suspiciousMin": 30,
                                  "highRiskMin": 60,
                                  "version": 0
                                }
                                """))
                .andExpect(status().isOk());

        AuditLog log = latestAudit(AuditAction.CLASSIFICATION_THRESHOLDS_UPDATED, "thr.audit@example.test");
        assertThat(log.getActorRole()).isEqualTo("ADMIN");
        assertThat(log.getEntityType()).isEqualTo("THRESHOLDS");
        assertNoSecrets(log);
    }

    @Test
    void simulationStartedAndStoppedWriteSanitizedAudits() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("sim.audit@example.test")
                .registeredLocation("Chennai")
                .build());
        String header = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        mockMvc.perform(post("/api/v1/customer/simulator/auto/start")
                        .header("Authorization", header)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "count": 2, "intervalMs": 5000 }
                                """))
                .andExpect(status().isAccepted());

        mockMvc.perform(post("/api/v1/customer/simulator/auto/stop")
                        .header("Authorization", header))
                .andExpect(status().isOk());

        AuditLog started = latestAudit(AuditAction.SIMULATION_STARTED, "sim.audit@example.test");
        assertThat(started.getActorRole()).isEqualTo("CUSTOMER");
        assertNoSecrets(started);

        AuditLog stopped = latestAudit(AuditAction.SIMULATION_STOPPED, "sim.audit@example.test");
        assertThat(stopped.getActorRole()).isEqualTo("CUSTOMER");
        assertNoSecrets(stopped);
    }

    @Test
    void scenarioRunWritesSanitizedAuditAndAdminEndpointFiltersReturnRows() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().email("admfilter.audit@example.test").build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("scen.audit@example.test")
                .registeredLocation("Chennai")
                .build());
        String custHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        mockMvc.perform(post("/api/v1/customer/simulator/scenarios/UNUSUAL_LOCATION/run")
                        .header("Authorization", custHeader))
                .andExpect(status().isOk());

        AuditLog log = latestAudit(AuditAction.SCENARIO_RUN, "scen.audit@example.test");
        assertThat(log.getActorRole()).isEqualTo("CUSTOMER");
        assertNoSecrets(log);

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .param("actor", "scen.audit")
                        .param("action", "SCENARIO_RUN")
                        .param("from", clock.instant().minusSeconds(60).toString())
                        .param("to", clock.instant().plusSeconds(60).toString())
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.content[0].action").value("SCENARIO_RUN"))
                .andExpect(jsonPath("$.content[0].actorEmail").value("scen.audit@example.test"));
    }

    private AuditLog latestAudit(AuditAction action, String actorEmail) {
        return auditLogRepository.findAll().stream()
                .filter(a -> a.getAction() == action && actorEmail.equals(a.getActorEmail()))
                .reduce((first, second) -> second)
                .orElseThrow();
    }

    private AuditLog latestAuditByEntity(AuditAction action, String entityId) {
        return auditLogRepository.findAll().stream()
                .filter(a -> a.getAction() == action && entityId.equals(a.getEntityId()))
                .reduce((first, second) -> second)
                .orElseThrow();
    }

    private void assertNoSecrets(AuditLog log) {
        if (log.getDetails() == null) {
            return;
        }
        String serialized = log.getDetails().toString();
        assertThat(serialized)
                .doesNotContain(SECRET_PASSWORD)
                .doesNotContain("WrongPassword999!")
                .doesNotContain("$2a$")
                .doesNotContain("$2b$")
                .doesNotContain("Bearer ")
                .doesNotContain("passwordHash")
                .doesNotContain("refreshToken");
    }

    private FraudAlert insertAlert(UUID customerId) {
        Instant now = clock.instant();
        UUID txId = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txId, customerId, new BigDecimal("45000.00"), "Audit Mart",
                TransactionType.CARD, "Mumbai", now, TransactionStatus.FLAGGED,
                50, com.frauddetection.transaction.domain.RiskClassification.SUSPICIOUS,
                TransactionSource.MANUAL, now));
        RiskAssessment assessment = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(), txId, (short) 50, 50, RiskClassification.SUSPICIOUS,
                List.of(), "Flagged",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        return alertService.createFor(txId, customerId, assessment.getId(), (short) 50, RiskClassification.SUSPICIOUS);
    }
}
