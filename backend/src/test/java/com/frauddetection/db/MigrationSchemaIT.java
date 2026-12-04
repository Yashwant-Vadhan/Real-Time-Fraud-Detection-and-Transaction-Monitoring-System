package com.frauddetection.db;

import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies Flyway migrations V1-V5 and PostgreSQL schema constraints (T1-008):
 * clean application to an empty schema, CHECK constraints, case-insensitive unique email,
 * and one-alert-per-transaction uniqueness.
 */
class MigrationSchemaIT extends AbstractIntegrationTest {

    private static final List<String> EXPECTED_TABLES = List.of(
            "audit_logs",
            "customer_profiles",
            "fraud_alerts",
            "fraud_cases",
            "fraud_rule_configurations",
            "investigation_notes",
            "investigation_status_history",
            "notifications",
            "risk_assessments",
            "risk_classification_config",
            "transactions",
            "users"
    );

    @Autowired
    private DataSource dataSource;

    @Test
    void migrationsApplyCleanlyToAnEmptySchemaAndCreateExpectedTablesAndIndexes() {
        String emptySchema = "flyway_empty_check_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        jdbcTemplate.execute("CREATE SCHEMA " + emptySchema);
        try {
            MigrateResult result = Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(emptySchema)
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();

            assertThat(result.success).isTrue();
            assertThat(result.migrationsExecuted).isEqualTo(5);

            List<String> createdTables = jdbcTemplate.queryForList(
                    "SELECT table_name FROM information_schema.tables "
                            + "WHERE table_schema = ? AND table_type = 'BASE TABLE' "
                            + "AND table_name <> 'flyway_schema_history' "
                            + "ORDER BY table_name",
                    String.class,
                    emptySchema);
            assertThat(createdTables).containsExactlyElementsOf(EXPECTED_TABLES);

            List<String> indexes = jdbcTemplate.queryForList(
                    "SELECT indexname FROM pg_indexes WHERE schemaname = ?",
                    String.class,
                    emptySchema);
            assertThat(indexes).contains(
                    "uq_users_email_lower",
                    "idx_txn_customer_ts",
                    "idx_txn_customer_status_ts",
                    "idx_txn_customer_merchant_ts",
                    "idx_txn_ts",
                    "idx_txn_classification",
                    "idx_txn_status",
                    "idx_fraud_alerts_status_created",
                    "idx_fraud_alerts_customer_created",
                    "idx_fraud_alerts_created",
                    "idx_fraud_cases_status_decided",
                    "idx_investigation_notes_alert_created",
                    "idx_investigation_history_alert_changed",
                    "idx_notifications_customer_read_created",
                    "idx_audit_logs_created",
                    "idx_audit_logs_actor_created",
                    "idx_audit_logs_action_created");
        } finally {
            jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + emptySchema + " CASCADE");
        }
    }

    @Test
    void rejectsInvalidTransactionStatusAndTypeAndClassification() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());

        assertThatThrownBy(() -> testData.insertTransaction(
                testData.transaction(customer.customerId()).status("PENDING").build()))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> testData.insertTransaction(
                testData.transaction(customer.customerId()).transactionType("CRYPTO").build()))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> testData.insertTransaction(
                testData.transaction(customer.customerId()).riskClassification("EXTREME").build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsNonPositiveTransactionAmount() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());

        assertThatThrownBy(() -> testData.insertTransaction(
                testData.transaction(customer.customerId()).amount(BigDecimal.ZERO).build()))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> testData.insertTransaction(
                testData.transaction(customer.customerId()).amount("-10.50").build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsRiskScoreOutsideZeroToHundred() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());

        assertThatThrownBy(() -> testData.insertTransaction(
                testData.transaction(customer.customerId()).riskScore(101).build()))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> testData.insertTransaction(
                testData.transaction(customer.customerId()).riskScore(-1).build()))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID validTxnId = testData.insertTransaction(testData.transaction(customer.customerId()).build());
        Timestamp now = Timestamp.from(clock.instant());

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO risk_assessments (id, transaction_id, risk_score, raw_score, classification, "
                        + "triggered_rules, explanation, config_snapshot, assessed_at) "
                        + "VALUES (?, ?, 101, 101, 'HIGH_RISK', '[]'::jsonb, 'invalid score', '{}'::jsonb, ?)",
                UUID.randomUUID(), validTxnId, now))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO risk_assessments (id, transaction_id, risk_score, raw_score, classification, "
                        + "triggered_rules, explanation, config_snapshot, assessed_at) "
                        + "VALUES (?, ?, 0, -5, 'NORMAL', '[]'::jsonb, 'negative raw', '{}'::jsonb, ?)",
                UUID.randomUUID(), validTxnId, now))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsInvalidClassificationThresholdOrderingAndSecondRow() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE risk_classification_config SET suspicious_min = 0, high_risk_min = 60 WHERE id = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE risk_classification_config SET suspicious_min = 60, high_risk_min = 60 WHERE id = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE risk_classification_config SET suspicious_min = 70, high_risk_min = 50 WHERE id = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE risk_classification_config SET suspicious_min = 30, high_risk_min = 101 WHERE id = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO risk_classification_config (id, suspicious_min, high_risk_min) VALUES (2, 30, 60)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsDuplicateEmailCaseInsensitivelyAndInvalidUserRole() {
        Timestamp now = Timestamp.from(clock.instant());
        jdbcTemplate.update(
                "INSERT INTO users (id, name, email, password_hash, role, enabled, created_at, updated_at) "
                        + "VALUES (?, 'Asha R', 'Asha.User@Example.Test', '$2a$04$abcdefghijklmnopqrstuv', 'CUSTOMER', true, ?, ?)",
                UUID.randomUUID(), now, now);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO users (id, name, email, password_hash, role, enabled, created_at, updated_at) "
                        + "VALUES (?, 'Asha Lower', 'asha.user@example.test', '$2a$04$abcdefghijklmnopqrstuv', 'CUSTOMER', true, ?, ?)",
                UUID.randomUUID(), now, now))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO users (id, name, email, password_hash, role, enabled, created_at, updated_at) "
                        + "VALUES (?, 'Asha Upper', 'ASHA.USER@EXAMPLE.TEST', '$2a$04$abcdefghijklmnopqrstuv', 'CUSTOMER', true, ?, ?)",
                UUID.randomUUID(), now, now))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO users (id, name, email, password_hash, role, enabled, created_at, updated_at) "
                        + "VALUES (?, 'Bad Role', 'badrole@example.test', '$2a$04$abcdefghijklmnopqrstuv', 'SUPERADMIN', true, ?, ?)",
                UUID.randomUUID(), now, now))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enforcesOneAlertPerTransactionAndValidAlertInvestigationStatuses() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());
        UUID txnId = testData.insertTransaction(
                testData.transaction(customer.customerId())
                        .amount("75000.00")
                        .status("BLOCKED")
                        .riskScore(65)
                        .riskClassification("HIGH_RISK")
                        .build());
        UUID assessmentId = UUID.randomUUID();
        Timestamp now = Timestamp.from(clock.instant());

        jdbcTemplate.update(
                "INSERT INTO risk_assessments (id, transaction_id, risk_score, raw_score, classification, "
                        + "triggered_rules, explanation, config_snapshot, assessed_at) "
                        + "VALUES (?, ?, 65, 65, 'HIGH_RISK', '[]'::jsonb, 'High risk', '{}'::jsonb, ?)",
                assessmentId, txnId, now);

        UUID alertId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO fraud_alerts (id, transaction_id, customer_id, risk_assessment_id, "
                        + "risk_score, risk_classification, severity, investigation_status, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, 65, 'HIGH_RISK', 'URGENT', 'UNDER_INVESTIGATION', ?, ?)",
                alertId, txnId, customer.customerId(), assessmentId, now, now);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO fraud_alerts (id, transaction_id, customer_id, risk_assessment_id, "
                        + "risk_score, risk_classification, severity, investigation_status, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, 65, 'HIGH_RISK', 'URGENT', 'UNDER_INVESTIGATION', ?, ?)",
                UUID.randomUUID(), txnId, customer.customerId(), assessmentId, now, now))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE fraud_alerts SET investigation_status = 'RESOLVED' WHERE id = ?",
                alertId))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO investigation_notes (id, alert_id, author_id, note, created_at) "
                        + "VALUES (?, ?, ?, '', ?)",
                UUID.randomUUID(), alertId, customer.userId(), now))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsUnknownRuleCodeAndOutOfRangeRuleWeight() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO fraud_rule_configurations (rule_code, enabled, weight, params) "
                        + "VALUES ('UNKNOWN_RULE', true, 10, '{}'::jsonb)"))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE fraud_rule_configurations SET weight = 101 WHERE rule_code = 'HIGH_VALUE'"))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE fraud_rule_configurations SET weight = -1 WHERE rule_code = 'HIGH_VALUE'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
