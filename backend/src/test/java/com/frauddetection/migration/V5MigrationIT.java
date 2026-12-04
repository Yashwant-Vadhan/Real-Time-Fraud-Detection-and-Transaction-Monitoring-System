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
class V5MigrationIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayRecordedV1ThroughV5AndCreatedAuditLogsIndexes() {
        Integer migrationCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version IN ('1','2','3','4','5') AND success = true",
                Integer.class);
        assertThat(migrationCount).isEqualTo(5);

        List<String> indexes = jdbcTemplate.queryForList(
                "SELECT indexname FROM pg_indexes WHERE tablename = 'audit_logs'",
                String.class);
        assertThat(indexes).contains(
                "idx_audit_logs_created",
                "idx_audit_logs_actor_created",
                "idx_audit_logs_action_created");
    }
}
