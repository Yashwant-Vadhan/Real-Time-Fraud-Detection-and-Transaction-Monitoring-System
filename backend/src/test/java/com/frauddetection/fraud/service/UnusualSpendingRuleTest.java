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

class UnusualSpendingRuleTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final UUID CUSTOMER_ID = UUID.randomUUID();
    private final UnusualSpendingRule rule = new UnusualSpendingRule();

    @Test
    void usesFallbackThresholdWhenHistoryBelowMinHistoryCount() {
        ConfigSnapshot config = defaultConfig();
        FakeTransactionHistoryPort history = new FakeTransactionHistoryPort(List.of(
                tx("100.00", true, 10),
                tx("100.00", true, 20),
                tx("100.00", true, 30),
                tx("100.00", true, 40),
                tx("500.00", false, 50)));

        RuleResult atFallback = rule.evaluate(context(new BigDecimal("20000.00"), config, history));
        assertThat(atFallback.triggered()).isFalse();
        assertThat(atFallback.evidence().get("basis")).isEqualTo("FALLBACK");

        RuleResult aboveFallback = rule.evaluate(context(new BigDecimal("20000.01"), config, history));
        assertThat(aboveFallback.triggered()).isTrue();
        assertThat(aboveFallback.evidence().get("basis")).isEqualTo("FALLBACK");
    }

    @Test
    void usesMedianWithEvenRoundingAndOddMiddleWhenSufficientHistory() {
        ConfigSnapshot config = defaultConfig();
        FakeTransactionHistoryPort oddHistory = new FakeTransactionHistoryPort(List.of(
                tx("100.00", true, 10),
                tx("200.00", true, 20),
                tx("300.00", true, 30),
                tx("400.00", true, 40),
                tx("500.00", true, 50)));

        RuleResult oddNotTriggered = rule.evaluate(context(new BigDecimal("900.00"), config, oddHistory));
        assertThat(oddNotTriggered.triggered()).isFalse();
        assertThat(oddNotTriggered.evidence().get("basis")).isEqualTo("MEDIAN");
        assertThat(oddNotTriggered.evidence().get("baselineMedian")).isEqualTo("300.00");

        RuleResult oddTriggered = rule.evaluate(context(new BigDecimal("900.01"), config, oddHistory));
        assertThat(oddTriggered.triggered()).isTrue();

        FakeTransactionHistoryPort evenHistory = new FakeTransactionHistoryPort(List.of(
                tx("100.00", true, 10),
                tx("200.00", true, 20),
                tx("300.01", true, 30),
                tx("300.02", true, 40),
                tx("400.00", true, 50),
                tx("500.00", true, 60)));
        RuleResult evenResult = rule.evaluate(context(new BigDecimal("900.07"), config, evenHistory));
        assertThat(evenResult.evidence().get("baselineMedian")).isEqualTo("300.02");
        assertThat(evenResult.triggered()).isTrue();
    }

    private static FakeTransactionHistoryPort.StoredTx tx(String amount, boolean approved, long secondsAgo) {
        return new FakeTransactionHistoryPort.StoredTx(
                CUSTOMER_ID, new BigDecimal(amount), "shop", "chennai", approved, NOW.minusSeconds(secondsAgo));
    }

    private static RuleContext context(BigDecimal amount, ConfigSnapshot config, FakeTransactionHistoryPort history) {
        return new RuleContext(
                new CandidateTransaction(CUSTOMER_ID, amount, "Shop", "shop", "UPI", "Chennai", "chennai", NOW),
                new CustomerSnapshot(CUSTOMER_ID, "Chennai", "chennai"),
                config,
                history,
                NOW);
    }

    private static ConfigSnapshot defaultConfig() {
        return new ConfigSnapshot(Map.of(
                RuleCode.UNUSUAL_SPENDING,
                new ConfigSnapshot.RuleConfigEntry(RuleCode.UNUSUAL_SPENDING, true, 20, Map.of(
                        "deviationMultiplier", new BigDecimal("3.0"),
                        "minHistoryCount", 5,
                        "baselineWindowDays", 90,
                        "baselineMaxSamples", 100,
                        "fallbackThreshold", new BigDecimal("20000.00")))),
                30,
                60);
    }
}
