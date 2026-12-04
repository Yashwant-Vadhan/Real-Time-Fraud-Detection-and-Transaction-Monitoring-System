package com.frauddetection.migration;

import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import com.frauddetection.auth.repository.UserRepository;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class V1MigrationIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerProfileRepository customerProfileRepository;

    @Autowired
    private Clock clock;

    @AfterEach
    void cleanUp() {
        customerProfileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void flywayRecordedV1Migration() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE version = '1' AND success = true",
                Integer.class);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void persistsUserAndCustomerProfileAndRejectsCaseDifferingDuplicateEmails() {
        Instant now = clock.instant();
        UUID userId = UUID.randomUUID();
        User user = new User(userId, "Alice", "Alice@Example.com", "$2a$04$dummyhashvalue000000000000000000000000000000000000", UserRole.CUSTOMER, true, now);
        userRepository.saveAndFlush(user);

        CustomerProfile profile = new CustomerProfile(UUID.randomUUID(), userId, "Mumbai", now);
        customerProfileRepository.saveAndFlush(profile);

        assertThat(userRepository.findByEmailIgnoreCase("alice@example.com")).isPresent();
        assertThat(customerProfileRepository.findByUserId(userId)).isPresent();

        User duplicate = new User(UUID.randomUUID(), "Alice Two", "alice@example.com", "$2a$04$dummyhashvalue000000000000000000000000000000000000", UserRole.CUSTOMER, true, now);
        assertThatThrownBy(() -> userRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
