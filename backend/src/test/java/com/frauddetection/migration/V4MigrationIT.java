package com.frauddetection.migration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class V4MigrationIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void flywayRecordedV4AndEnforcesNoteLengthCheck() {
        Integer v4Count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '4' AND success = true",
                Integer.class);
        assertThat(v4Count).isEqualTo(1);

        Integer tableCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_name IN "
                        + "('fraud_alerts','fraud_cases','investigation_notes','investigation_status_history','notifications')",
                Integer.class);
        assertThat(tableCount).isEqualTo(5);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO investigation_notes (id, alert_id, author_id, note, created_at) VALUES (?, ?, ?, ?, now())",
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), ""))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
