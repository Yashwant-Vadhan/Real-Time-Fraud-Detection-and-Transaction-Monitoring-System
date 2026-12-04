package com.frauddetection.support;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Registers shared integration-test beans: deterministic {@link MutableClock},
 * {@link DatabaseCleaner}, {@link TestJwtHelper}, and {@link TestDataBuilders}.
 */
@TestConfiguration
public class IntegrationTestConfig {

    @Bean
    @Primary
    public MutableClock mutableClock() {
        return new MutableClock();
    }

    @Bean
    public DatabaseCleaner databaseCleaner(JdbcTemplate jdbcTemplate) {
        return new DatabaseCleaner(jdbcTemplate);
    }

    @Bean
    public TestJwtHelper testJwtHelper(
            @Value("${app.jwt.secret}") String jwtSecret,
            @Value("${app.jwt.expiry-minutes:60}") long expiryMinutes,
            MutableClock mutableClock) {
        return new TestJwtHelper(jwtSecret, expiryMinutes, mutableClock);
    }

    @Bean
    public TestDataBuilders testDataBuilders(
            JdbcTemplate jdbcTemplate,
            MutableClock mutableClock,
            @Value("${app.security.bcrypt-strength:4}") int bcryptStrength) {
        return new TestDataBuilders(jdbcTemplate, mutableClock, bcryptStrength);
    }
}
