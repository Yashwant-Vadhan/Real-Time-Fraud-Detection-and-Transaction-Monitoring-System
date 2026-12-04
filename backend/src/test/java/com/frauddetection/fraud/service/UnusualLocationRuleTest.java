package com.frauddetection.fraud.service;

import com.frauddetection.fraud.domain.CandidateTransaction;
import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.CustomerSnapshot;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UnusualLocationRuleTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final UUID CUSTOMER_ID = UUID.randomUUID();
    private final UnusualLocationRule rule = new UnusualLocationRule();

    @Test
    void treatsRegisteredAndApprovedLookbackLocationsAsKnownAndExcludesFlaggedOrExpired() {
        ConfigSnapshot config = defaultConfig();
        FakeTransactionHistoryPort history = new FakeTransactionHistoryPort(List.of(
                new FakeTransactionHistoryPort.StoredTx(CUSTOMER_ID, new BigDecimal("100.00"), "s", "mumbai", true, NOW.minus(10, ChronoUnit.DAYS)),
                new FakeTransactionHistoryPort.StoredTx(CUSTOMER_ID, new BigDecimal("100.00"), "s", "dubai", false, NOW.minus(5, ChronoUnit.DAYS)),
                new FakeTransactionHistoryPort.StoredTx(CUSTOMER_ID, new BigDecimal("100.00"), "s", "london", true, NOW.minus(181, ChronoUnit.DAYS))));

        assertThat(rule.evaluate(context("chennai", config, history)).triggered()).isFalse();
        assertThat(rule.evaluate(context("mumbai", config, history)).triggered()).isFalse();

        RuleResult flaggedLoc = rule.evaluate(context("dubai", config, history));
        assertThat(flaggedLoc.triggered()).isTrue();
        assertThat(flaggedLoc.reason()).contains("dubai");

        RuleResult expiredLoc = rule.evaluate(context("london", config, history));
        assertThat(expiredLoc.triggered()).isTrue();
    }

    private static RuleContext context(String locationNormalized, ConfigSnapshot config, FakeTransactionHistoryPort history) {
        return new RuleContext(
                new CandidateTransaction(
                        CUSTOMER_ID, new BigDecimal("100.00"), "Shop", "shop", "UPI",
                        locationNormalized, locationNormalized, NOW),
                new CustomerSnapshot(CUSTOMER_ID, "Chennai", "chennai"),
                config,
                history,
                NOW);
    }

    private static ConfigSnapshot defaultConfig() {
        return new ConfigSnapshot(Map.of(
                RuleCode.UNUSUAL_LOCATION,
                new ConfigSnapshot.RuleConfigEntry(RuleCode.UNUSUAL_LOCATION, true, 15, Map.of(
                        "lookbackDays", 180))),
                30,
                60);
    }
}
