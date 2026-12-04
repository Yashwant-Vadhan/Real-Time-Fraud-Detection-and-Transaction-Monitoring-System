package com.frauddetection.simulation;

import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration tests for C15 & C16 fraud scenario endpoints (T3-018, DESIGN §7.5 & §10.4).
 */
class FraudScenarioControllerIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void listScenariosReturnsAllEightAndEnforcesAuth() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("catalog.scen@example.test")
                .registeredLocation("Chennai")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        mockMvc.perform(get("/api/v1/customer/simulator/scenarios"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/customer/simulator/scenarios").header("Authorization", adminHeader))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/customer/simulator/scenarios").header("Authorization", customerHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[0].code").value("HIGH_VALUE"))
                .andExpect(jsonPath("$[7].code").value("COMBO_ALL"));
    }

    @Test
    void allEightScenariosProduceDesignOutcomesOnFreshCustomersAndRecordAuditLogs() throws Exception {
        // 1. HIGH_VALUE -> 1 txn, score 50 SUSPICIOUS/FLAGGED
        JsonNode highValue = runOnFreshCustomer("hv.scen@example.test", "HIGH_VALUE");
        assertThat(highValue.get("transactions")).hasSize(1);
        assertAllFraudScenarioSource(highValue);
        assertThat(highValue.get("expectedRulesTriggered").asBoolean()).isTrue();
        assertThat(highValue.get("transactions").get(0).get("riskScore").asInt()).isEqualTo(50);
        assertThat(highValue.get("transactions").get(0).get("status").asString()).isEqualTo("FLAGGED");

        // 2. REPEATED -> 3 txns, final score 25 NORMAL/APPROVED
        JsonNode repeated = runOnFreshCustomer("rep.scen@example.test", "REPEATED");
        assertThat(repeated.get("transactions")).hasSize(3);
        assertAllFraudScenarioSource(repeated);
        assertThat(repeated.get("expectedRulesTriggered").asBoolean()).isTrue();
        assertThat(repeated.get("transactions").get(2).get("riskScore").asInt()).isEqualTo(25);
        assertThat(repeated.get("transactions").get(2).get("status").asString()).isEqualTo("APPROVED");

        // 3. UNUSUAL_SPENDING -> 5 seeded + 1 spike = 6 txns, UNUSUAL_SPENDING triggered
        JsonNode spending = runOnFreshCustomer("spend.scen@example.test", "UNUSUAL_SPENDING");
        assertThat(spending.get("transactions")).hasSize(6);
        assertAllFraudScenarioSource(spending);
        assertThat(spending.get("expectedRulesTriggered").asBoolean()).isTrue();
        assertThat(spending.get("notes").asString()).contains("Seeded 5 baseline");

        // 4. UNUSUAL_LOCATION -> 1 txn, score 15 NORMAL/APPROVED
        JsonNode location = runOnFreshCustomer("loc.scen@example.test", "UNUSUAL_LOCATION");
        assertThat(location.get("transactions")).hasSize(1);
        assertAllFraudScenarioSource(location);
        assertThat(location.get("expectedRulesTriggered").asBoolean()).isTrue();
        assertThat(location.get("transactions").get(0).get("riskScore").asInt()).isEqualTo(15);
        assertThat(location.get("transactions").get(0).get("status").asString()).isEqualTo("APPROVED");

        // 5. HIGH_FREQUENCY -> 6 txns, final score 10 NORMAL/APPROVED
        JsonNode freq = runOnFreshCustomer("freq.scen@example.test", "HIGH_FREQUENCY");
        assertThat(freq.get("transactions")).hasSize(6);
        assertAllFraudScenarioSource(freq);
        assertThat(freq.get("expectedRulesTriggered").asBoolean()).isTrue();
        assertThat(freq.get("transactions").get(5).get("riskScore").asInt()).isEqualTo(10);
        assertThat(freq.get("transactions").get(5).get("status").asString()).isEqualTo("APPROVED");

        // 6. COMBO_VALUE_LOCATION -> 1 txn, score 65 HIGH_RISK/BLOCKED
        JsonNode comboValLoc = runOnFreshCustomer("cvl.scen@example.test", "COMBO_VALUE_LOCATION");
        assertThat(comboValLoc.get("transactions")).hasSize(1);
        assertAllFraudScenarioSource(comboValLoc);
        assertThat(comboValLoc.get("expectedRulesTriggered").asBoolean()).isTrue();
        assertThat(comboValLoc.get("transactions").get(0).get("riskScore").asInt()).isEqualTo(65);
        assertThat(comboValLoc.get("transactions").get(0).get("status").asString()).isEqualTo("BLOCKED");

        // 7. COMBO_REPEAT_FREQUENCY -> 6 txns, final score 35 SUSPICIOUS/FLAGGED
        JsonNode comboRepFreq = runOnFreshCustomer("crf.scen@example.test", "COMBO_REPEAT_FREQUENCY");
        assertThat(comboRepFreq.get("transactions")).hasSize(6);
        assertAllFraudScenarioSource(comboRepFreq);
        assertThat(comboRepFreq.get("expectedRulesTriggered").asBoolean()).isTrue();
        assertThat(comboRepFreq.get("transactions").get(5).get("riskScore").asInt()).isEqualTo(35);
        assertThat(comboRepFreq.get("transactions").get(5).get("status").asString()).isEqualTo("FLAGGED");

        // 8. COMBO_ALL -> 6 txns, final score 100 HIGH_RISK/BLOCKED, all 5 rules triggered
        JsonNode comboAll = runOnFreshCustomer("call.scen@example.test", "COMBO_ALL");
        assertThat(comboAll.get("transactions")).hasSize(6);
        assertAllFraudScenarioSource(comboAll);
        assertThat(comboAll.get("expectedRulesTriggered").asBoolean()).isTrue();
        assertThat(comboAll.get("triggeredRules")).hasSize(5);
        assertThat(comboAll.get("transactions").get(5).get("riskScore").asInt()).isEqualTo(100);
        assertThat(comboAll.get("transactions").get(5).get("status").asString()).isEqualTo("BLOCKED");

        Integer auditCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'SCENARIO_RUN'",
                Integer.class);
        assertThat(auditCount).isEqualTo(8);
    }

    @Test
    void guardsReturnScenarioNotReadySimulationCapReachedAndExpectedRulesTriggeredFalse() throws Exception {
        // 1. SCENARIO_NOT_READY when frequency window collides with UNUSUAL_SPENDING seeding
        TestDataBuilders.TestCustomer busyCustomer = testData.insertCustomer(testData.user()
                .email("busy.scen@example.test")
                .registeredLocation("Chennai")
                .build());
        String busyHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(busyCustomer.userId()));

        mockMvc.perform(post("/api/v1/customer/simulator/scenarios/HIGH_VALUE/run")
                        .header("Authorization", busyHeader))
                .andExpect(status().isOk());

        MvcResult notReadyResult = mockMvc.perform(post("/api/v1/customer/simulator/scenarios/UNUSUAL_SPENDING/run")
                        .header("Authorization", busyHeader))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCENARIO_NOT_READY"))
                .andReturn();
        assertThat(notReadyResult.getResponse().getContentAsString()).contains("seconds");

        // 2. SIMULATION_CAP_REACHED when customer is at the 1000 simulated transaction cap
        TestDataBuilders.TestCustomer cappedCustomer = testData.insertCustomer(testData.user()
                .email("capped.scen@example.test")
                .registeredLocation("Chennai")
                .build());
        String cappedHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(cappedCustomer.userId()));

        jdbcTemplate.update("""
                INSERT INTO transactions (
                    id, customer_id, amount, merchant_name, merchant_normalized,
                    transaction_type, location, location_normalized, transaction_timestamp,
                    status, risk_score, risk_classification, source, created_at
                )
                SELECT gen_random_uuid(), ?, 100.00, 'Seed Mart', 'seed mart',
                       'UPI', 'Chennai', 'chennai', ?::timestamptz,
                       'APPROVED', 0, 'NORMAL', 'AUTO_SIMULATION', ?::timestamptz
                FROM generate_series(1, 1000)
                """,
                cappedCustomer.customerId(),
                clock.instant().minusSeconds(7200).toString(),
                clock.instant().minusSeconds(7200).toString());

        mockMvc.perform(post("/api/v1/customer/simulator/scenarios/HIGH_VALUE/run")
                        .header("Authorization", cappedHeader))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SIMULATION_CAP_REACHED"));

        // 3. expectedRulesTriggered = false when HIGH_VALUE rule is disabled
        TestDataBuilders.TestCustomer disabledCustomer = testData.insertCustomer(testData.user()
                .email("disabled.scen@example.test")
                .registeredLocation("Chennai")
                .build());
        String disabledHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(disabledCustomer.userId()));

        jdbcTemplate.update("UPDATE fraud_rule_configurations SET enabled = false WHERE rule_code = 'HIGH_VALUE'");
        try {
            mockMvc.perform(post("/api/v1/customer/simulator/scenarios/HIGH_VALUE/run")
                            .header("Authorization", disabledHeader))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.expectedRulesTriggered").value(false))
                    .andExpect(jsonPath("$.notes").value(org.hamcrest.Matchers.containsString("disabled")));
        } finally {
            jdbcTemplate.update("UPDATE fraud_rule_configurations SET enabled = true WHERE rule_code = 'HIGH_VALUE'");
        }

        // 4. Unknown scenario returns 404 NOT_FOUND
        mockMvc.perform(post("/api/v1/customer/simulator/scenarios/UNKNOWN_CODE/run")
                        .header("Authorization", busyHeader))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private JsonNode runOnFreshCustomer(String email, String scenarioCode) throws Exception {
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

    private static void assertAllFraudScenarioSource(JsonNode response) {
        for (JsonNode tx : response.get("transactions")) {
            assertThat(tx.get("source").asString()).isEqualTo("FRAUD_SCENARIO");
            assertThat(tx.has("customerName")).isFalse();
        }
    }
}
