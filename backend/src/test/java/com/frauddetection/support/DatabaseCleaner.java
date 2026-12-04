package com.frauddetection.support;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Isolates PostgreSQL integration tests by truncating all non-configuration application tables
 * and restoring fraud rule and classification threshold defaults from PRD Appendix A.
 */
public class DatabaseCleaner {

    static final String HIGH_VALUE_PARAMS =
            "{\"absoluteLimit\":50000.00,\"customerMaxFactor\":1.5,\"minHistoryCount\":5,\"historyWindowDays\":90}";
    static final String REPEATED_TXN_PARAMS =
            "{\"repeatCount\":3,\"windowSeconds\":300,\"amountTolerancePercent\":0.0}";
    static final String UNUSUAL_SPENDING_PARAMS =
            "{\"deviationMultiplier\":3.0,\"minHistoryCount\":5,\"baselineWindowDays\":90,"
                    + "\"baselineMaxSamples\":100,\"fallbackThreshold\":20000.00}";
    static final String UNUSUAL_LOCATION_PARAMS =
            "{\"lookbackDays\":180}";
    static final String HIGH_FREQUENCY_PARAMS =
            "{\"maxTransactions\":5,\"windowSeconds\":600}";

    private static final Set<String> PRESERVED_TABLES = Set.of(
            "flyway_schema_history",
            "fraud_rule_configurations",
            "risk_classification_config"
    );

    private static final String TABLE_LIST_SQL =
            "SELECT table_name FROM information_schema.tables "
                    + "WHERE table_schema = 'public' AND table_type = 'BASE TABLE' "
                    + "ORDER BY table_name";

    private static final String UPSERT_RULE_SQL =
            "INSERT INTO fraud_rule_configurations "
                    + "(rule_code, enabled, weight, params, version, updated_by, updated_at) "
                    + "VALUES (?, true, ?, CAST(? AS jsonb), 0, NULL, now()) "
                    + "ON CONFLICT (rule_code) DO UPDATE SET "
                    + "enabled = EXCLUDED.enabled, "
                    + "weight = EXCLUDED.weight, "
                    + "params = EXCLUDED.params, "
                    + "version = 0, "
                    + "updated_by = NULL, "
                    + "updated_at = now()";

    private static final String UPSERT_THRESHOLDS_SQL =
            "INSERT INTO risk_classification_config "
                    + "(id, suspicious_min, high_risk_min, version, updated_by, updated_at) "
                    + "VALUES (1, 30, 60, 0, NULL, now()) "
                    + "ON CONFLICT (id) DO UPDATE SET "
                    + "suspicious_min = 30, "
                    + "high_risk_min = 60, "
                    + "version = 0, "
                    + "updated_by = NULL, "
                    + "updated_at = now()";

    private final JdbcTemplate jdbcTemplate;

    public DatabaseCleaner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Truncates all application tables except Flyway and seeded config tables, then restores Appendix A defaults. */
    public void clean() {
        List<String> existingTables = jdbcTemplate.queryForList(TABLE_LIST_SQL, String.class);
        truncateApplicationTables(existingTables);
        restoreDefaultConfig(existingTables);
    }

    /** Restores fraud_rule_configurations and risk_classification_config to PRD Appendix A defaults if present. */
    public void restoreDefaultConfig() {
        List<String> existingTables = jdbcTemplate.queryForList(TABLE_LIST_SQL, String.class);
        restoreDefaultConfig(existingTables);
    }

    private void truncateApplicationTables(List<String> existingTables) {
        List<String> toTruncate = existingTables.stream()
                .filter(name -> !PRESERVED_TABLES.contains(name))
                .toList();
        if (toTruncate.isEmpty()) {
            return;
        }
        String joined = toTruncate.stream()
                .map(name -> "\"public\".\"" + name + "\"")
                .collect(Collectors.joining(", "));
        jdbcTemplate.execute("TRUNCATE TABLE " + joined + " RESTART IDENTITY CASCADE");
    }

    private void restoreDefaultConfig(List<String> existingTables) {
        if (existingTables.contains("fraud_rule_configurations")) {
            jdbcTemplate.update(
                    "DELETE FROM fraud_rule_configurations WHERE rule_code NOT IN "
                            + "('HIGH_VALUE', 'REPEATED_TXN', 'UNUSUAL_SPENDING', 'UNUSUAL_LOCATION', 'HIGH_FREQUENCY')");
            upsertRule("HIGH_VALUE", 30, HIGH_VALUE_PARAMS);
            upsertRule("REPEATED_TXN", 25, REPEATED_TXN_PARAMS);
            upsertRule("UNUSUAL_SPENDING", 20, UNUSUAL_SPENDING_PARAMS);
            upsertRule("UNUSUAL_LOCATION", 15, UNUSUAL_LOCATION_PARAMS);
            upsertRule("HIGH_FREQUENCY", 10, HIGH_FREQUENCY_PARAMS);
        }
        if (existingTables.contains("risk_classification_config")) {
            jdbcTemplate.update(UPSERT_THRESHOLDS_SQL);
        }
    }

    private void upsertRule(String ruleCode, int weight, String paramsJson) {
        jdbcTemplate.update(UPSERT_RULE_SQL, ruleCode, weight, paramsJson);
    }
}
