package com.frauddetection.support;

import com.frauddetection.common.web.RequestIdFilter;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Clock;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Shared base class for all PostgreSQL integration tests ({@code *IT}).
 * Runs against {@code frauddb_test} (single-threaded Failsafe) with deterministic clock reset
 * and database cleanup before each test. Tests commit real transactions without rollback.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(IntegrationTestConfig.class)
public abstract class AbstractIntegrationTest {

    @Autowired
    protected WebApplicationContext webApplicationContext;

    @Autowired
    protected RequestIdFilter requestIdFilter;

    @Autowired
    protected MutableClock mutableClock;

    @Autowired
    protected Clock clock;

    @Autowired
    protected DatabaseCleaner databaseCleaner;

    @Autowired
    protected TestJwtHelper jwtHelper;

    @Autowired
    protected TestDataBuilders testData;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected MockMvc mockMvc;

    @BeforeEach
    void setUpIntegrationTest() {
        mutableClock.reset();
        databaseCleaner.clean();
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(requestIdFilter)
                .apply(springSecurity())
                .build();
    }
}
