package com.frauddetection.simulation;

import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Scenario integration tests (T3-019) verifying all 8 DESIGN §7.5 scenarios at default
 * configuration, persisted risk assessments (alerts-ready data), dynamic config derivation,
 * disabled-rule handling, and guard conditions.
 */
class ScenarioIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void eightScenariosMatchDesign75TableAndPersistAlertsReadyAssessments() throws Exception {
        // 1. HIGH_VALUE -> 1 txn, amount = 50000 * 1.2 = 60000, score 50 SUSPICIOUS / FLAGGED
        JsonNode highValue = runScenario("s1.highvalue@example.test", "HIGH_VALUE");
        assertScenarioOutcome(highValue, 1, 50, "SUSPICIOUS", "FLAGGED",
                List.of("HIGH_VALUE"), List.of("HIGH_VALUE", "UNUSUAL_SPENDING"), true);

        // 2. REPEATED -> 3 txns, final score 25 NORMAL / APPROVED
        JsonNode repeated = runScenario("s2.repeated@example.test", "REPEATED");
        assertScenarioOutcome(repeated, 3, 25, "NORMAL", "APPROVED",
                List.of("REPEATED_TXN"), List.of("REPEATED_TXN"), true);

        // 3. UNUSUAL_SPENDING -> 5 baseline + 1 spike = 6 txns (spike triggers UNUSUAL_SPENDING + velocity/value)
        JsonNode unusualSpending = runScenario("s3.spending@example.test", "UNUSUAL_SPENDING");
        assertScenarioOutcome(unusualSpending, 6, 60, "HIGH_RISK", "BLOCKED",
                List.of("UNUSUAL_SPENDING"), List.of("UNUSUAL_SPENDING"), true);

        // 4. UNUSUAL_LOCATION -> 1 txn, score 15 NORMAL / APPROVED
        JsonNode unusualLocation = runScenario("s4.location@example.test", "UNUSUAL_LOCATION");
        assertScenarioOutcome(unusualLocation, 1, 15, "NORMAL", "APPROVED",
                List.of("UNUSUAL_LOCATION"), List.of("UNUSUAL_LOCATION"), true);

        // 5. HIGH_FREQUENCY -> 6 txns, final score 10 NORMAL / APPROVED
        JsonNode highFrequency = runScenario("s5.frequency@example.test", "HIGH_FREQUENCY");
        assertScenarioOutcome(highFrequency, 6, 10, "NORMAL", "APPROVED",
                List.of("HIGH_FREQUENCY"), List.of("HIGH_FREQUENCY"), true);

        // 6. COMBO_VALUE_LOCATION -> 1 txn, score 65 HIGH_RISK / BLOCKED
        JsonNode comboValueLoc = runScenario("s6.combovl@example.test", "COMBO_VALUE_LOCATION");
        assertScenarioOutcome(comboValueLoc, 1, 65, "HIGH_RISK", "BLOCKED",
                List.of("HIGH_VALUE", "UNUSUAL_LOCATION"),
                List.of("HIGH_VALUE", "UNUSUAL_SPENDING", "UNUSUAL_LOCATION"), true);

        // 7. COMBO_REPEAT_FREQUENCY -> 6 txns, final score 35 SUSPICIOUS / FLAGGED
        JsonNode comboRepeatFreq = runScenario("s7.comborf@example.test", "COMBO_REPEAT_FREQUENCY");
        assertScenarioOutcome(comboRepeatFreq, 6, 35, "SUSPICIOUS", "FLAGGED",
                List.of("REPEATED_TXN", "HIGH_FREQUENCY"),
                List.of("REPEATED_TXN", "HIGH_FREQUENCY"), true);

        // 8. COMBO_ALL -> 6 txns, final score 100 HIGH_RISK / BLOCKED, all 5 rules
        JsonNode comboAll = runScenario("s8.comboall@example.test", "COMBO_ALL");
        assertScenarioOutcome(comboAll, 6, 100, "HIGH_RISK", "BLOCKED",
                List.of("HIGH_VALUE", "REPEATED_TXN", "UNUSUAL_SPENDING", "UNUSUAL_LOCATION", "HIGH_FREQUENCY"),
                List.of("HIGH_VALUE", "REPEATED_TXN", "UNUSUAL_SPENDING", "UNUSUAL_LOCATION", "HIGH_FREQUENCY"), true);
    }

    @Test
    void disablingRuleViaAdminApiSetsExpectedRulesTriggeredFalseWithoutErrorAndReactsToConfigChanges() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        // Disable UNUSUAL_LOCATION via Admin REST API
        mockMvc.perform(put("/api/v1/admin/rules/UNUSUAL_LOCATION")
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "enabled": false,
                                  "weight": 15,
                                  "params": { "lookbackDays": 180 },
                                  "version": 0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rule.enabled").value(false));

        try {
            JsonNode result = runScenario("s.disabled.loc@example.test", "UNUSUAL_LOCATION");
            assertThat(result.get("expectedRulesTriggered").asBoolean()).isFalse();
            assertThat(jsonStringList(result.get("expectedRules"))).containsExactly("UNUSUAL_LOCATION");
            assertThat(jsonStringList(result.get("triggeredRules"))).doesNotContain("UNUSUAL_LOCATION");
            assertThat(result.get("transactions")).hasSize(1);
            assertThat(result.get("transactions").get(0).get("riskScore").asInt()).isZero();
            assertThat(result.get("transactions").get(0).get("status").asString()).isEqualTo("APPROVED");
        } finally {
            mockMvc.perform(put("/api/v1/admin/rules/UNUSUAL_LOCATION")
                            .header("Authorization", adminHeader)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "enabled": true,
                                      "weight": 15,
                                      "params": { "lookbackDays": 180 },
                                      "version": 1
                                    }
                                    """))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void guardsEnforceScenarioNotReadyAndSimulationCapReached() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("s.guard.ready@example.test")
                .registeredLocation("Chennai")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        // Seed 1 recent transaction so UNUSUAL_SPENDING's 5-txn seeding + spike (6 txns) collides with HIGH_FREQUENCY (max 5)
        mockMvc.perform(post("/api/v1/customer/simulator/scenarios/HIGH_VALUE/run")
                        .header("Authorization", customerHeader))
                .andExpect(status().isOk());

        MvcResult conflict = mockMvc.perform(post("/api/v1/customer/simulator/scenarios/UNUSUAL_SPENDING/run")
                        .header("Authorization", customerHeader))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCENARIO_NOT_READY"))
                .andReturn();
        assertThat(conflict.getResponse().getContentAsString()).contains("seconds");

        // Cap guard: customer at 1000 simulated transactions
        TestDataBuilders.TestCustomer cappedCustomer = testData.insertCustomer(testData.user()
                .email("s.guard.cap@example.test")
                .registeredLocation("Chennai")
                .build());
        String cappedHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(cappedCustomer.userId()));

        jdbcTemplate.update("""
                INSERT INTO transactions (
                    id, customer_id, amount, merchant_name, merchant_normalized,
                    transaction_type, location, location_normalized, transaction_timestamp,
                    status, risk_score, risk_classification, source, created_at
                )
                SELECT gen_random_uuid(), ?, 100.00, 'Cap Seed', 'cap seed',
                       'UPI', 'Chennai', 'chennai', ?::timestamptz,
                       'APPROVED', 0, 'NORMAL', 'FRAUD_SCENARIO', ?::timestamptz
                FROM generate_series(1, 1000)
                """,
                cappedCustomer.customerId(),
                clock.instant().minusSeconds(7200).toString(),
                clock.instant().minusSeconds(7200).toString());

        mockMvc.perform(post("/api/v1/customer/simulator/scenarios/UNUSUAL_LOCATION/run")
                        .header("Authorization", cappedHeader))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SIMULATION_CAP_REACHED"));
    }

    private JsonNode runScenario(String email, String scenarioCode) throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email(email)
                .registeredLocation("Chennai")
                .build());
        String header = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        MvcResult result = mockMvc.perform(post("/api/v1/customer/simulator/scenarios/{code}/run", scenarioCode)
                        .header("Authorization", header))
                .andExpect(status().isOk())
                .andReturn();
        return OBJECT_MAPPER.readTree(result.getResponse().getContentAsString());
    }

    private void assertScenarioOutcome(
            JsonNode response,
            int expectedTxnCount,
            int expectedFinalScore,
            String expectedFinalClassification,
            String expectedFinalStatus,
            List<String> expectedRules,
            List<String> expectedTriggeredUnion,
            boolean expectedRulesTriggered) {
        JsonNode txns = response.get("transactions");
        assertThat(txns).hasSize(expectedTxnCount);
        assertThat(response.get("expectedRulesTriggered").asBoolean()).isEqualTo(expectedRulesTriggered);
        assertThat(jsonStringList(response.get("expectedRules"))).containsExactlyElementsOf(expectedRules);
        assertThat(jsonStringList(response.get("triggeredRules"))).containsAll(expectedTriggeredUnion);

        JsonNode lastTxn = txns.get(expectedTxnCount - 1);
        assertThat(lastTxn.get("riskScore").asInt()).isEqualTo(expectedFinalScore);
        assertThat(lastTxn.get("riskClassification").asString()).isEqualTo(expectedFinalClassification);
        assertThat(lastTxn.get("status").asString()).isEqualTo(expectedFinalStatus);

        for (JsonNode txn : txns) {
            assertThat(txn.get("source").asString()).isEqualTo("FRAUD_SCENARIO");
            UUID txId = UUID.fromString(txn.get("id").asString());
            RiskAssessment assessment = riskAssessmentRepository.findByTransactionId(txId).orElseThrow();
            assertThat(assessment.getRiskScore()).isEqualTo((short) txn.get("riskScore").asInt());
            assertThat(assessment.getClassification())
                    .isEqualTo(RiskClassification.valueOf(txn.get("riskClassification").asString()));
            assertThat(assessment.getExplanation()).isNotBlank();
            assertThat(new BigDecimal(txn.get("amount").asString())).isPositive();
        }
    }

    private static List<String> jsonStringList(JsonNode arrayNode) {
        List<String> values = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            values.add(item.asString());
        }
        return values;
    }
}
