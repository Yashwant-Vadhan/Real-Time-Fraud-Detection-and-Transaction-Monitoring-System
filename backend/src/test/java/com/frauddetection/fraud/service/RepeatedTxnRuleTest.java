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

class RepeatedTxnRuleTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final UUID CUSTOMER_ID = UUID.randomUUID();
    private final RepeatedTxnRule rule = new RepeatedTxnRule();

    @Test
    void respectsInclusiveWindowBoundaryAndZeroTolerance() {
        ConfigSnapshot config = config(3, 300, "0.0");
        Instant atBoundary = NOW.minusSeconds(300);
        Instant outsideBoundary = atBoundary.minusMillis(1);

        FakeTransactionHistoryPort history = new FakeTransactionHistoryPort(List.of(
                new FakeTransactionHistoryPort.StoredTx(CUSTOMER_ID, new BigDecimal("500.00"), "cafe", "chennai", false, atBoundary),
                new FakeTransactionHistoryPort.StoredTx(CUSTOMER_ID, new BigDecimal("500.00"), "cafe", "chennai", true, NOW.minusSeconds(10)),
                new FakeTransactionHistoryPort.StoredTx(CUSTOMER_ID, new BigDecimal("500.00"), "cafe", "chennai", true, outsideBoundary)));

        RuleResult triggered = rule.evaluate(context(new BigDecimal("500.00"), "cafe", config, history));
        assertThat(triggered.triggered()).isTrue();
        assertThat(triggered.evidence().get("count")).isEqualTo(3);

        RuleResult diffAmount = rule.evaluate(context(new BigDecimal("500.01"), "cafe", config, history));
        assertThat(diffAmount.triggered()).isFalse();
        assertThat(diffAmount.evidence().get("count")).isEqualTo(1);
    }

    @Test
    void appliesPositiveAmountTolerance() {
        ConfigSnapshot config = config(3, 300, "10.0");
        FakeTransactionHistoryPort history = new FakeTransactionHistoryPort(List.of(
                new FakeTransactionHistoryPort.StoredTx(CUSTOMER_ID, new BigDecimal("900.00"), "cafe", "chennai", true, NOW.minusSeconds(30)),
                new FakeTransactionHistoryPort.StoredTx(CUSTOMER_ID, new BigDecimal("1100.00"), "cafe", "chennai", true, NOW.minusSeconds(20))));

        RuleResult result = rule.evaluate(context(new BigDecimal("1000.00"), "cafe", config, history));
        assertThat(result.triggered()).isTrue();
        assertThat(result.evidence().get("count")).isEqualTo(3);
    }

    private static RuleContext context(
            BigDecimal amount,
            String merchantNormalized,
            ConfigSnapshot config,
            FakeTransactionHistoryPort history) {
        return new RuleContext(
                new CandidateTransaction(CUSTOMER_ID, amount, "Cafe", merchantNormalized, "UPI", "Chennai", "chennai", NOW),
                new CustomerSnapshot(CUSTOMER_ID, "Chennai", "chennai"),
                config,
                history,
                NOW);
    }

    private static ConfigSnapshot config(int repeatCount, int windowSeconds, String tolerance) {
        return new ConfigSnapshot(Map.of(
                RuleCode.REPEATED_TXN,
                new ConfigSnapshot.RuleConfigEntry(RuleCode.REPEATED_TXN, true, 25, Map.of(
                        "repeatCount", repeatCount,
                        "windowSeconds", windowSeconds,
                        "amountTolerancePercent", new BigDecimal(tolerance)))),
                30,
                60);
    }
}
