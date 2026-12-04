package com.frauddetection.support;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Value;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the shared integration-test infrastructure (T1-009):
 * database isolation across repeated runs, Appendix A config restoration,
 * deterministic MutableClock control, PostgreSQL frauddb_test target, and BCrypt strength 4.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IntegrationTestFoundationIT extends AbstractIntegrationTest {

    private static final String SCRATCH_TABLE = "it_foundation_isolation_scratch";

    @Value("${app.security.bcrypt-strength}")
    private int bcryptStrength;

    @BeforeAll
    void createScratchTable() {
        jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS " + SCRATCH_TABLE + " (id integer PRIMARY KEY, label text NOT NULL)");
    }

    @AfterAll
    void dropScratchTable() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS " + SCRATCH_TABLE);
    }

    @RepeatedTest(10)
    void runsIsolatedOnFraudDbTestTenTimesInARow() throws Exception {
        String currentDatabase = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
        assertThat(currentDatabase).isEqualTo("frauddb_test");
        assertThat(bcryptStrength).isEqualTo(4);

        Integer existingRows = jdbcTemplate.queryForObject("SELECT count(*) FROM " + SCRATCH_TABLE, Integer.class);
        assertThat(existingRows).isZero();

        jdbcTemplate.update("INSERT INTO " + SCRATCH_TABLE + " (id, label) VALUES (1, 'committed-row')");
        Integer afterInsert = jdbcTemplate.queryForObject("SELECT count(*) FROM " + SCRATCH_TABLE, Integer.class);
        assertThat(afterInsert).isEqualTo(1);

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void cleanerRestoresAppendixADefaultsAfterConfigMutation() {
        boolean createdRulesTable = ensureConfigTableExists(
                "fraud_rule_configurations",
                "CREATE TABLE fraud_rule_configurations ("
                        + "rule_code varchar(40) PRIMARY KEY, "
                        + "enabled boolean NOT NULL DEFAULT true, "
                        + "weight smallint NOT NULL, "
                        + "params jsonb NOT NULL, "
                        + "version bigint NOT NULL DEFAULT 0, "
                        + "updated_by uuid NULL, "
                        + "updated_at timestamptz NOT NULL DEFAULT now())");
        boolean createdThresholdsTable = ensureConfigTableExists(
                "risk_classification_config",
                "CREATE TABLE risk_classification_config ("
                        + "id smallint PRIMARY KEY, "
                        + "suspicious_min smallint NOT NULL, "
                        + "high_risk_min smallint NOT NULL, "
                        + "version bigint NOT NULL DEFAULT 0, "
                        + "updated_by uuid NULL, "
                        + "updated_at timestamptz NOT NULL DEFAULT now())");
        try {
            databaseCleaner.restoreDefaultConfig();

            jdbcTemplate.update(
                    "UPDATE fraud_rule_configurations "
                            + "SET enabled = false, weight = 99, params = CAST('{\"absoluteLimit\":1.00}' AS jsonb), version = 7 "
                            + "WHERE rule_code = 'HIGH_VALUE'");
            jdbcTemplate.update("DELETE FROM fraud_rule_configurations WHERE rule_code = 'HIGH_FREQUENCY'");
            jdbcTemplate.update(
                    "UPDATE risk_classification_config SET suspicious_min = 10, high_risk_min = 95, version = 4 WHERE id = 1");

            databaseCleaner.clean();

            assertRuleRestored("HIGH_VALUE", 30, DatabaseCleaner.HIGH_VALUE_PARAMS);
            assertRuleRestored("REPEATED_TXN", 25, DatabaseCleaner.REPEATED_TXN_PARAMS);
            assertRuleRestored("UNUSUAL_SPENDING", 20, DatabaseCleaner.UNUSUAL_SPENDING_PARAMS);
            assertRuleRestored("UNUSUAL_LOCATION", 15, DatabaseCleaner.UNUSUAL_LOCATION_PARAMS);
            assertRuleRestored("HIGH_FREQUENCY", 10, DatabaseCleaner.HIGH_FREQUENCY_PARAMS);

            Map<String, Object> thresholds = jdbcTemplate.queryForMap(
                    "SELECT suspicious_min, high_risk_min, version FROM risk_classification_config WHERE id = 1");
            assertThat(((Number) thresholds.get("suspicious_min")).intValue()).isEqualTo(30);
            assertThat(((Number) thresholds.get("high_risk_min")).intValue()).isEqualTo(60);
            assertThat(((Number) thresholds.get("version")).longValue()).isZero();
        } finally {
            if (createdThresholdsTable) {
                jdbcTemplate.execute("DROP TABLE IF EXISTS risk_classification_config");
            }
            if (createdRulesTable) {
                jdbcTemplate.execute("DROP TABLE IF EXISTS fraud_rule_configurations");
            }
        }
    }

    @Test
    void clockAdvancesDeterministicallyAndResetsBetweenTests() {
        assertThat(clock).isSameAs(mutableClock);
        assertThat(clock.instant()).isEqualTo(MutableClock.DEFAULT_INSTANT);

        Instant expectedAfterAdvance = MutableClock.DEFAULT_INSTANT
                .plusSeconds(90)
                .plus(Duration.ofMinutes(15))
                .plus(Duration.ofDays(2));

        mutableClock.advanceSeconds(90);
        mutableClock.advanceMinutes(15);
        mutableClock.advanceDays(2);

        assertThat(clock.instant()).isEqualTo(expectedAfterAdvance);

        mutableClock.reset();
        assertThat(clock.instant()).isEqualTo(MutableClock.DEFAULT_INSTANT);
    }

    private boolean ensureConfigTableExists(String tableName, String createDdl) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.tables "
                        + "WHERE table_schema = 'public' AND table_name = ?",
                Integer.class,
                tableName);
        if (count != null && count > 0) {
            return false;
        }
        jdbcTemplate.execute(createDdl);
        return true;
    }

    private void assertRuleRestored(String ruleCode, int expectedWeight, String expectedParamsJson) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT enabled, weight, version, (params = CAST(? AS jsonb)) AS params_match "
                        + "FROM fraud_rule_configurations WHERE rule_code = ?",
                expectedParamsJson,
                ruleCode);
        assertThat(row.get("enabled")).isEqualTo(Boolean.TRUE);
        assertThat(((Number) row.get("weight")).intValue()).isEqualTo(expectedWeight);
        assertThat(((Number) row.get("version")).longValue()).isZero();
        assertThat(row.get("params_match")).isEqualTo(Boolean.TRUE);
    }
}
