package com.frauddetection.migration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class V2MigrationIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayRecordedV2AndCreatedIndexesAndConstraints() {
        Integer v2Count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '2' AND success = true",
                Integer.class);
        assertThat(v2Count).isEqualTo(1);

        List<String> indexes = jdbcTemplate.queryForList(
                "SELECT indexname FROM pg_indexes WHERE tablename = 'transactions'",
                String.class);
        assertThat(indexes).contains(
                "idx_txn_customer_ts",
                "idx_txn_customer_status_ts",
                "idx_txn_customer_merchant_ts",
                "idx_txn_ts",
                "idx_txn_classification",
                "idx_txn_status");

        Integer uniqueAssessmentIdx = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM pg_constraint WHERE conrelid = 'risk_assessments'::regclass AND contype = 'u'",
                Integer.class);
        assertThat(uniqueAssessmentIdx).isGreaterThanOrEqualTo(1);
    }
}
