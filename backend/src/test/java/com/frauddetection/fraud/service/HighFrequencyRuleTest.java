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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HighFrequencyRuleTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final UUID CUSTOMER_ID = UUID.randomUUID();
    private final HighFrequencyRule rule = new HighFrequencyRule();

    @Test
    void countsAllStatusesWithinInclusiveWindowAndTriggersStrictlyAboveMax() {
        ConfigSnapshot config = defaultConfig();
        Instant atBoundary = NOW.minusSeconds(600);
        Instant outsideBoundary = atBoundary.minusMillis(1);

        FakeTransactionHistoryPort atMaxHistory = new FakeTransactionHistoryPort(List.of(
                tx(true, atBoundary),
                tx(false, NOW.minusSeconds(400)),
                tx(true, NOW.minusSeconds(300)),
                tx(false, NOW.minusSeconds(200)),
                tx(true, outsideBoundary)));

        RuleResult atMax = rule.evaluate(context(config, atMaxHistory));
        assertThat(atMax.triggered()).isFalse();
        assertThat(atMax.evidence().get("observedCount")).isEqualTo(5);

        FakeTransactionHistoryPort aboveMaxHistory = new FakeTransactionHistoryPort(List.of(
                tx(true, atBoundary),
                tx(false, NOW.minusSeconds(400)),
                tx(true, NOW.minusSeconds(300)),
                tx(false, NOW.minusSeconds(200)),
                tx(true, NOW.minusSeconds(100))));

        RuleResult aboveMax = rule.evaluate(context(config, aboveMaxHistory));
        assertThat(aboveMax.triggered()).isTrue();
        assertThat(aboveMax.evidence().get("observedCount")).isEqualTo(6);
        assertThat(aboveMax.reason()).contains("6 transactions within 600s exceeds the maximum of 5");
    }

    private static FakeTransactionHistoryPort.StoredTx tx(boolean approved, Instant ts) {
        return new FakeTransactionHistoryPort.StoredTx(
                CUSTOMER_ID, new BigDecimal("100.00"), "shop", "chennai", approved, ts);
    }

    private static RuleContext context(ConfigSnapshot config, FakeTransactionHistoryPort history) {
        return new RuleContext(
                new CandidateTransaction(
                        CUSTOMER_ID, new BigDecimal("100.00"), "Shop", "shop", "UPI",
                        "Chennai", "chennai", NOW),
                new CustomerSnapshot(CUSTOMER_ID, "Chennai", "chennai"),
                config,
                history,
                NOW);
    }

    private static ConfigSnapshot defaultConfig() {
        return new ConfigSnapshot(Map.of(
                RuleCode.HIGH_FREQUENCY,
                new ConfigSnapshot.RuleConfigEntry(RuleCode.HIGH_FREQUENCY, true, 10, Map.of(
                        "maxTransactions", 5,
                        "windowSeconds", 600))),
                30,
                60);
    }
}
