package com.frauddetection.simulation;

import com.frauddetection.simulation.service.AutoSimulationService;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 2 simulator API integration tests (T2-012):
 * C11 (limits), C12 (start auto), C13 (stop auto), C14 (auto status),
 * covering success, live progress, clean stop, validation, 401, and 403.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class SimulatorApiIT extends AbstractIntegrationTest {

    private final JsonParser jsonParser = JsonParserFactory.getJsonParser();

    @Autowired
    private AutoSimulationService autoSimulationService;

    @Test
    void returnsConfiguredLimitsAndCountsOnlyNonManualTransactionsTowardCap() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("limits.sim@example.test")
                .build());
        String header = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        testData.insertTransaction(testData.transaction(customer.customerId()).source("MANUAL").build());
        testData.insertTransaction(testData.transaction(customer.customerId()).source("AUTO_SIMULATION").build());
        testData.insertTransaction(testData.transaction(customer.customerId()).source("FRAUD_SCENARIO").build());

        mockMvc.perform(get("/api/v1/customer/simulator/limits")
                        .header("Authorization", header))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxAutoCount").value(50))
                .andExpect(jsonPath("$.minIntervalSeconds").value(1))
                .andExpect(jsonPath("$.maxIntervalSeconds").value(60))
                .andExpect(jsonPath("$.defaultCount").value(10))
                .andExpect(jsonPath("$.defaultIntervalSeconds").value(5))
                .andExpect(jsonPath("$.maxScenarioTransactions").value(12))
                .andExpect(jsonPath("$.simulatedCap").value(1000))
                .andExpect(jsonPath("$.simulatedUsed").value(2));
    }

    @Test
    void startsAutoRunObservesGeneratedProgressViaStatusAndStopsCleanly() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("lifecycle.sim@example.test")
                .registeredLocation("Chennai")
                .build());
        String header = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        try {
            mockMvc.perform(get("/api/v1/customer/simulator/auto/status")
                            .header("Authorization", header))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.state").value("IDLE"));

            mockMvc.perform(post("/api/v1/customer/simulator/auto/start")
                            .header("Authorization", header)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"count\":10,\"intervalSeconds\":1}"))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.state").value("RUNNING"))
                    .andExpect(jsonPath("$.requested").value(10))
                    .andExpect(jsonPath("$.intervalSeconds").value(1))
                    .andExpect(jsonPath("$.startedAt").isNotEmpty());

            // Second concurrent run for the same customer is rejected with 409
            mockMvc.perform(post("/api/v1/customer/simulator/auto/start")
                            .header("Authorization", header)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"count\":5,\"intervalSeconds\":5}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("SIMULATION_ALREADY_RUNNING"));

            // Observe background progress via GET /auto/status without Thread.sleep
            int observedGenerated = awaitGeneratedAtLeastOne(header, Duration.ofSeconds(5));
            assertThat(observedGenerated).isGreaterThanOrEqualTo(1);

            Integer persistedAutoCount = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM transactions WHERE customer_id = ? AND source = 'AUTO_SIMULATION'",
                    Integer.class,
                    customer.customerId());
            assertThat(persistedAutoCount).isGreaterThanOrEqualTo(1);

            mockMvc.perform(post("/api/v1/customer/simulator/auto/stop")
                            .header("Authorization", header))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.state").value("STOPPED"))
                    .andExpect(jsonPath("$.finishedAt").isNotEmpty());

            Integer startedAudits = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM audit_logs WHERE action = 'SIMULATION_STARTED'", Integer.class);
            Integer stoppedAudits = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM audit_logs WHERE action = 'SIMULATION_STOPPED'", Integer.class);
            assertThat(startedAudits).isEqualTo(1);
            assertThat(stoppedAudits).isEqualTo(1);
        } finally {
            autoSimulationService.stop(customer.customerId());
        }
    }

    @Test
    void rejectsOutOfRangeAutoSimulationBoundsAndEnforces401And403() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());
        UUID adminId = testData.insertUser(testData.user().admin().build());

        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        for (String invalid : new String[]{
                "{\"count\":0,\"intervalSeconds\":5}",
                "{\"count\":51,\"intervalSeconds\":5}",
                "{\"count\":5,\"intervalSeconds\":0}",
                "{\"count\":5,\"intervalSeconds\":61}"
        }) {
            mockMvc.perform(post("/api/v1/customer/simulator/auto/start")
                            .header("Authorization", customerHeader)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }

        // Anonymous -> 401
        mockMvc.perform(get("/api/v1/customer/simulator/limits")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/customer/simulator/auto/status")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/customer/simulator/auto/start")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/customer/simulator/auto/stop")).andExpect(status().isUnauthorized());

        // Admin -> 403
        mockMvc.perform(get("/api/v1/customer/simulator/limits").header("Authorization", adminHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/customer/simulator/auto/status").header("Authorization", adminHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/customer/simulator/auto/start").header("Authorization", adminHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/customer/simulator/auto/stop").header("Authorization", adminHeader))
                .andExpect(status().isForbidden());
    }

    private int awaitGeneratedAtLeastOne(String authHeader, Duration timeout) throws Exception {
        long deadlineNanos = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadlineNanos) {
            MvcResult res = mockMvc.perform(get("/api/v1/customer/simulator/auto/status")
                            .header("Authorization", authHeader))
                    .andExpect(status().isOk())
                    .andReturn();
            Map<String, Object> body = jsonParser.parseMap(res.getResponse().getContentAsString());
            int generated = ((Number) body.get("generated")).intValue();
            if (generated >= 1) {
                return generated;
            }
            LockSupport.parkNanos(Duration.ofMillis(50).toNanos());
        }
        return 0;
    }
}
