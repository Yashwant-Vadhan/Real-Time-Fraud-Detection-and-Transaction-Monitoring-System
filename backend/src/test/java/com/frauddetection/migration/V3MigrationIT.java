package com.frauddetection.migration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class V3MigrationIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void seedsFiveRulesAndThresholdsMatchingPrdAppendixA() {
        Integer v3Count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '3' AND success = true",
                Integer.class);
        assertThat(v3Count).isEqualTo(1);

        Integer ruleCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM fraud_rule_configurations",
                Integer.class);
        assertThat(ruleCount).isEqualTo(5);

        Integer highValueWeight = jdbcTemplate.queryForObject(
                "SELECT weight FROM fraud_rule_configurations WHERE rule_code = 'HIGH_VALUE'",
                Integer.class);
        assertThat(highValueWeight).isEqualTo(30);

        Map<String, Object> thresholds = jdbcTemplate.queryForMap(
                "SELECT suspicious_min, high_risk_min FROM risk_classification_config WHERE id = 1");
        assertThat(((Number) thresholds.get("suspicious_min")).intValue()).isEqualTo(30);
        assertThat(((Number) thresholds.get("high_risk_min")).intValue()).isEqualTo(60);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE risk_classification_config SET suspicious_min = 60, high_risk_min = 60 WHERE id = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
