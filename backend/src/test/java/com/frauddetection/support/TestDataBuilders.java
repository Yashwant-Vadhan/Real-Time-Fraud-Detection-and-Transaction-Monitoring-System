package com.frauddetection.support;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Fluent synthetic test-data builders and JDBC persistence helpers for users, customers, and transactions.
 */
public class TestDataBuilders {

    private static final String INSERT_USER_SQL =
            "INSERT INTO users (id, name, email, password_hash, role, enabled, "
                    + "failed_login_attempts, locked_until, last_login_at, created_at, updated_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, ?)";

    private static final String INSERT_CUSTOMER_SQL =
            "INSERT INTO customer_profiles (id, user_id, registered_location, created_at, updated_at) "
                    + "VALUES (?, ?, ?, ?, ?)";

    private static final String INSERT_TRANSACTION_SQL =
            "INSERT INTO transactions (id, customer_id, amount, merchant_name, merchant_normalized, "
                    + "transaction_type, location, location_normalized, transaction_timestamp, "
                    + "status, risk_score, risk_classification, source, created_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;
    private final BCryptPasswordEncoder passwordEncoder;

    public TestDataBuilders(JdbcTemplate jdbcTemplate, Clock clock, int bcryptStrength) {
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
        this.passwordEncoder = new BCryptPasswordEncoder(bcryptStrength);
    }

    /** Creates a new user builder with valid synthetic defaults. */
    public UserBuilder user() {
        return new UserBuilder(clock.instant());
    }

    /** Creates a new transaction builder for the given customer with valid synthetic defaults. */
    public TransactionBuilder transaction(UUID customerId) {
        return new TransactionBuilder(customerId, clock.instant());
    }

    /** Persists a user row directly into the users table and returns the user ID. */
    public UUID insertUser(UserSpec spec) {
        String hash = passwordEncoder.encode(spec.rawPassword());
        Timestamp createdTs = Timestamp.from(spec.createdAt());
        Timestamp lockedTs = spec.lockedUntil() == null ? null : Timestamp.from(spec.lockedUntil());
        jdbcTemplate.update(
                INSERT_USER_SQL,
                spec.id(),
                spec.name(),
                spec.email().toLowerCase(Locale.ROOT),
                hash,
                spec.role(),
                spec.enabled(),
                spec.failedLoginAttempts(),
                lockedTs,
                createdTs,
                createdTs);
        return spec.id();
    }

    /** Persists a CUSTOMER user and linked customer_profiles row and returns both IDs. */
    public TestCustomer insertCustomer(UserSpec spec) {
        UserSpec customerSpec = new UserSpec(
                spec.id(),
                spec.name(),
                spec.email().toLowerCase(Locale.ROOT),
                spec.rawPassword(),
                "CUSTOMER",
                spec.enabled(),
                spec.registeredLocation(),
                spec.failedLoginAttempts(),
                spec.lockedUntil(),
                spec.createdAt());
        insertUser(customerSpec);
        UUID customerId = UUID.randomUUID();
        Timestamp createdTs = Timestamp.from(customerSpec.createdAt());
        jdbcTemplate.update(
                INSERT_CUSTOMER_SQL,
                customerId,
                customerSpec.id(),
                customerSpec.registeredLocation(),
                createdTs,
                createdTs);
        return new TestCustomer(
                customerSpec.id(),
                customerId,
                customerSpec.name(),
                customerSpec.email(),
                customerSpec.rawPassword(),
                customerSpec.registeredLocation());
    }

    /** Persists a transaction row directly into transactions and returns the transaction ID. */
    public UUID insertTransaction(TransactionSpec spec) {
        BigDecimal scaled = spec.amount().setScale(2, RoundingMode.HALF_UP);
        Timestamp txnTs = Timestamp.from(spec.transactionTimestamp());
        jdbcTemplate.update(
                INSERT_TRANSACTION_SQL,
                spec.id(),
                spec.customerId(),
                scaled,
                spec.merchantName(),
                normalize(spec.merchantName()),
                spec.transactionType(),
                spec.location(),
                normalize(spec.location()),
                txnTs,
                spec.status(),
                spec.riskScore(),
                spec.riskClassification(),
                spec.source(),
                txnTs);
        return spec.id();
    }

    /** Normalizes text per TECH_RULES section 4 rule 6 (trim, Locale.ROOT lower-case, collapse whitespace). */
    public static String normalize(String input) {
        return input.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    public record UserSpec(
            UUID id,
            String name,
            String email,
            String rawPassword,
            String role,
            boolean enabled,
            String registeredLocation,
            int failedLoginAttempts,
            Instant lockedUntil,
            Instant createdAt) {
    }

    public record TestCustomer(
            UUID userId,
            UUID customerId,
            String name,
            String email,
            String rawPassword,
            String registeredLocation) {
    }

    public record TransactionSpec(
            UUID id,
            UUID customerId,
            BigDecimal amount,
            String merchantName,
            String transactionType,
            String location,
            Instant transactionTimestamp,
            String status,
            int riskScore,
            String riskClassification,
            String source) {
    }

    public static final class UserBuilder {
        private UUID id = UUID.randomUUID();
        private String name = "Test Customer";
        private String email = "customer-" + UUID.randomUUID().toString().substring(0, 8) + "@example.test";
        private String rawPassword = "TestPassword1";
        private String role = "CUSTOMER";
        private boolean enabled = true;
        private String registeredLocation = "Chennai";
        private int failedLoginAttempts = 0;
        private Instant lockedUntil;
        private Instant createdAt;

        private UserBuilder(Instant createdAt) {
            this.createdAt = createdAt;
        }

        public UserBuilder id(UUID id) {
            this.id = id;
            return this;
        }

        public UserBuilder name(String name) {
            this.name = name;
            return this;
        }

        public UserBuilder email(String email) {
            this.email = email;
            return this;
        }

        public UserBuilder rawPassword(String rawPassword) {
            this.rawPassword = rawPassword;
            return this;
        }

        public UserBuilder role(String role) {
            this.role = role;
            return this;
        }

        public UserBuilder admin() {
            this.role = "ADMIN";
            this.name = "Test Admin";
            return this;
        }

        public UserBuilder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public UserBuilder registeredLocation(String registeredLocation) {
            this.registeredLocation = registeredLocation;
            return this;
        }

        public UserBuilder failedLoginAttempts(int failedLoginAttempts) {
            this.failedLoginAttempts = failedLoginAttempts;
            return this;
        }

        public UserBuilder lockedUntil(Instant lockedUntil) {
            this.lockedUntil = lockedUntil;
            return this;
        }

        public UserBuilder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public UserSpec build() {
            return new UserSpec(
                    id, name, email, rawPassword, role, enabled,
                    registeredLocation, failedLoginAttempts, lockedUntil, createdAt);
        }
    }

    public static final class TransactionBuilder {
        private UUID id = UUID.randomUUID();
        private final UUID customerId;
        private BigDecimal amount = new BigDecimal("500.00");
        private String merchantName = "Grocery Mart";
        private String transactionType = "UPI";
        private String location = "Chennai";
        private Instant transactionTimestamp;
        private String status = "APPROVED";
        private int riskScore = 0;
        private String riskClassification = "NORMAL";
        private String source = "MANUAL";

        private TransactionBuilder(UUID customerId, Instant timestamp) {
            this.customerId = customerId;
            this.transactionTimestamp = timestamp;
        }

        public TransactionBuilder id(UUID id) {
            this.id = id;
            return this;
        }

        public TransactionBuilder amount(String amount) {
            this.amount = new BigDecimal(amount).setScale(2, RoundingMode.HALF_UP);
            return this;
        }

        public TransactionBuilder amount(BigDecimal amount) {
            this.amount = amount.setScale(2, RoundingMode.HALF_UP);
            return this;
        }

        public TransactionBuilder merchantName(String merchantName) {
            this.merchantName = merchantName;
            return this;
        }

        public TransactionBuilder transactionType(String transactionType) {
            this.transactionType = transactionType;
            return this;
        }

        public TransactionBuilder location(String location) {
            this.location = location;
            return this;
        }

        public TransactionBuilder timestamp(Instant timestamp) {
            this.transactionTimestamp = timestamp;
            return this;
        }

        public TransactionBuilder status(String status) {
            this.status = status;
            return this;
        }

        public TransactionBuilder riskScore(int riskScore) {
            this.riskScore = riskScore;
            return this;
        }

        public TransactionBuilder riskClassification(String riskClassification) {
            this.riskClassification = riskClassification;
            return this;
        }

        public TransactionBuilder source(String source) {
            this.source = source;
            return this;
        }

        public TransactionSpec build() {
            return new TransactionSpec(
                    id, customerId, amount, merchantName, transactionType, location,
                    transactionTimestamp, status, riskScore, riskClassification, source);
        }
    }
}
