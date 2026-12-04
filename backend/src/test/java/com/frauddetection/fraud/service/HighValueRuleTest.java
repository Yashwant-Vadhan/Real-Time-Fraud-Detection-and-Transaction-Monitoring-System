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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HighValueRuleTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final UUID CUSTOMER_ID = UUID.randomUUID();
    private final HighValueRule rule = new HighValueRule();

    @Test
    void doesNotTriggerAtExactAbsoluteLimitAndTriggersOneCentAbove() {
        ConfigSnapshot config = defaultConfig();
        FakeTransactionHistoryPort emptyHistory = new FakeTransactionHistoryPort(List.of());

        RuleResult atLimit = rule.evaluate(context(new BigDecimal("50000.00"), config, emptyHistory));
        assertThat(atLimit.triggered()).isFalse();

        RuleResult aboveLimit = rule.evaluate(context(new BigDecimal("50000.01"), config, emptyHistory));
        assertThat(aboveLimit.triggered()).isTrue();
        assertThat(aboveLimit.evidence().get("basis")).isEqualTo(List.of("ABSOLUTE_LIMIT"));
        assertThat(aboveLimit.reason()).contains("exceeds the absolute limit ₹50,000.00");
    }

    @Test
    void triggersOnCustomerHistoryBasisAndBothBases() {
        ConfigSnapshot config = defaultConfig();
        List<FakeTransactionHistoryPort.StoredTx> history = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            history.add(new FakeTransactionHistoryPort.StoredTx(
                    CUSTOMER_ID, new BigDecimal("10000.00"), "shop", "chennai", true, NOW.minusSeconds(3600L * (i + 1))));
        }
        FakeTransactionHistoryPort port = new FakeTransactionHistoryPort(history);

        RuleResult atCustLimit = rule.evaluate(context(new BigDecimal("15000.00"), config, port));
        assertThat(atCustLimit.triggered()).isFalse();

        RuleResult custTriggered = rule.evaluate(context(new BigDecimal("15000.01"), config, port));
        assertThat(custTriggered.triggered()).isTrue();
        assertThat(custTriggered.evidence().get("basis")).isEqualTo(List.of("CUSTOMER_HISTORY"));
        assertThat(custTriggered.reason()).contains("1.5× the customer's largest approved amount ₹10,000.00");

        RuleResult bothTriggered = rule.evaluate(context(new BigDecimal("60000.00"), config, port));
        assertThat(bothTriggered.triggered()).isTrue();
        assertThat(bothTriggered.evidence().get("basis")).isEqualTo(List.of("ABSOLUTE_LIMIT", "CUSTOMER_HISTORY"));
        assertThat(bothTriggered.reason())
                .contains("absolute limit")
                .contains("largest approved amount");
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
                RuleCode.HIGH_VALUE,
                new ConfigSnapshot.RuleConfigEntry(RuleCode.HIGH_VALUE, true, 30, Map.of(
                        "absoluteLimit", new BigDecimal("50000.00"),
                        "customerMaxFactor", new BigDecimal("1.5"),
                        "minHistoryCount", 5,
                        "historyWindowDays", 90))),
                30,
                60);
    }
}
