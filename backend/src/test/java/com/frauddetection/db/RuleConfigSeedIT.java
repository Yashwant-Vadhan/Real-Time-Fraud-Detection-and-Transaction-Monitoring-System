package com.frauddetection.db;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.frauddetection.support.AbstractIntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies that Flyway V3 seeds in {@code fraud_rule_configurations} and {@code risk_classification_config}
 * match PRD Appendix A and DESIGN section 5.4 exactly (T1-008).
 */
class RuleConfigSeedIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final Map<String, ExpectedRuleSeed> APPENDIX_A_RULES = buildAppendixARules();

    @Autowired
    private DataSource dataSource;

    @Test
    void freshV3MigrationSeedsMatchPrdAppendixAExactly() throws Exception {
        String tempSchema = "flyway_seed_check_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        jdbcTemplate.execute("CREATE SCHEMA " + tempSchema);
        try {
            Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(tempSchema)
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();

            assertSchemaMatchesAppendixA(tempSchema);
        } finally {
            jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + tempSchema + " CASCADE");
        }
    }

    @Test
    void publicSchemaDefaultsMatchPrdAppendixAAndDeviationFailsAssertion() throws Exception {
        assertSchemaMatchesAppendixA("public");

        // Prove the seed-equality assertion fails when any Appendix A value changes
        jdbcTemplate.update("UPDATE fraud_rule_configurations SET weight = 31 WHERE rule_code = 'HIGH_VALUE'");
        assertThatThrownBy(() -> assertSchemaMatchesAppendixA("public"))
                .isInstanceOf(AssertionError.class);

        databaseCleaner.restoreDefaultConfig();
        jdbcTemplate.update("UPDATE risk_classification_config SET high_risk_min = 65 WHERE id = 1");
        assertThatThrownBy(() -> assertSchemaMatchesAppendixA("public"))
                .isInstanceOf(AssertionError.class);

        databaseCleaner.restoreDefaultConfig();
        jdbcTemplate.update(
                "UPDATE fraud_rule_configurations "
                        + "SET params = jsonb_set(params, '{lookbackDays}', '90'::jsonb) "
                        + "WHERE rule_code = 'UNUSUAL_LOCATION'");
        assertThatThrownBy(() -> assertSchemaMatchesAppendixA("public"))
                .isInstanceOf(AssertionError.class);
    }

    private void assertSchemaMatchesAppendixA(String schema) throws Exception {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT rule_code, enabled, weight, params::text AS params_json, version "
                        + "FROM \"" + schema + "\".fraud_rule_configurations ORDER BY rule_code");

        assertThat(rows).hasSize(APPENDIX_A_RULES.size());
        int totalWeight = 0;

        for (Map<String, Object> row : rows) {
            String code = (String) row.get("rule_code");
            ExpectedRuleSeed expected = APPENDIX_A_RULES.get(code);
            assertThat(expected).as("Unexpected rule code %s", code).isNotNull();
            assertThat(row.get("enabled")).as("enabled for %s", code).isEqualTo(expected.enabled());
            int actualWeight = ((Number) row.get("weight")).intValue();
            assertThat(actualWeight).as("weight for %s", code).isEqualTo(expected.weight());
            assertThat(((Number) row.get("version")).longValue()).as("version for %s", code).isZero();
            totalWeight += actualWeight;

            Map<String, Object> actualParams = OBJECT_MAPPER.readValue(
                    (String) row.get("params_json"), new TypeReference<>() {});
            assertParamsEqual(code, expected.params(), actualParams);
        }

        assertThat(totalWeight).isEqualTo(100);

        List<Map<String, Object>> thresholds = jdbcTemplate.queryForList(
                "SELECT id, suspicious_min, high_risk_min, version "
                        + "FROM \"" + schema + "\".risk_classification_config");
        assertThat(thresholds).hasSize(1);
        Map<String, Object> thresholdRow = thresholds.get(0);
        assertThat(((Number) thresholdRow.get("id")).intValue()).isEqualTo(1);
        assertThat(((Number) thresholdRow.get("suspicious_min")).intValue()).isEqualTo(30);
        assertThat(((Number) thresholdRow.get("high_risk_min")).intValue()).isEqualTo(60);
        assertThat(((Number) thresholdRow.get("version")).longValue()).isZero();
    }

    private static void assertParamsEqual(
            String ruleCode,
            Map<String, BigDecimal> expectedParams,
            Map<String, Object> actualParams) {
        assertThat(actualParams.keySet())
                .as("parameter keys for %s", ruleCode)
                .containsExactlyInAnyOrderElementsOf(expectedParams.keySet());
        for (Map.Entry<String, BigDecimal> entry : expectedParams.entrySet()) {
            Object rawActual = actualParams.get(entry.getKey());
            assertThat(rawActual).as("%s.%s", ruleCode, entry.getKey()).isNotNull();
            BigDecimal actualNumeric = new BigDecimal(rawActual.toString());
            assertThat(actualNumeric)
                    .as("%s.%s", ruleCode, entry.getKey())
                    .isEqualByComparingTo(entry.getValue());
        }
    }

    private static Map<String, ExpectedRuleSeed> buildAppendixARules() {
        Map<String, ExpectedRuleSeed> map = new LinkedHashMap<>();
        map.put("HIGH_VALUE", new ExpectedRuleSeed(true, 30, Map.of(
                "absoluteLimit", new BigDecimal("50000.00"),
                "customerMaxFactor", new BigDecimal("1.5"),
                "minHistoryCount", new BigDecimal("5"),
                "historyWindowDays", new BigDecimal("90"))));
        map.put("REPEATED_TXN", new ExpectedRuleSeed(true, 25, Map.of(
                "repeatCount", new BigDecimal("3"),
                "windowSeconds", new BigDecimal("300"),
                "amountTolerancePercent", new BigDecimal("0.0"))));
        map.put("UNUSUAL_SPENDING", new ExpectedRuleSeed(true, 20, Map.of(
                "deviationMultiplier", new BigDecimal("3.0"),
                "minHistoryCount", new BigDecimal("5"),
                "baselineWindowDays", new BigDecimal("90"),
                "baselineMaxSamples", new BigDecimal("100"),
                "fallbackThreshold", new BigDecimal("20000.00"))));
        map.put("UNUSUAL_LOCATION", new ExpectedRuleSeed(true, 15, Map.of(
                "lookbackDays", new BigDecimal("180"))));
        map.put("HIGH_FREQUENCY", new ExpectedRuleSeed(true, 10, Map.of(
                "maxTransactions", new BigDecimal("5"),
                "windowSeconds", new BigDecimal("600"))));
        return Map.copyOf(map);
    }

    private record ExpectedRuleSeed(boolean enabled, int weight, Map<String, BigDecimal> params) {
    }
}
