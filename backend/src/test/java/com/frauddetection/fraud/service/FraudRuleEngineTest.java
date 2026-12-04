package com.frauddetection.fraud.service;

import com.frauddetection.fraud.domain.CandidateTransaction;
import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.CustomerSnapshot;
import com.frauddetection.fraud.domain.FraudRule;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class FraudRuleEngineTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final UUID CUSTOMER_ID = UUID.randomUUID();

    @Test
    void evaluatesEnabledRulesInFixedOrderAndSkipsDisabledRules() {
        List<RuleCode> evaluatedOrder = new ArrayList<>();
        List<FraudRule> unorderedBeans = List.of(
                stubRule(RuleCode.HIGH_FREQUENCY, evaluatedOrder),
                stubRule(RuleCode.UNUSUAL_LOCATION, evaluatedOrder),
                stubRule(RuleCode.UNUSUAL_SPENDING, evaluatedOrder),
                stubRule(RuleCode.REPEATED_TXN, evaluatedOrder),
                stubRule(RuleCode.HIGH_VALUE, evaluatedOrder));

        FraudRuleEngine engine = new FraudRuleEngine(unorderedBeans);

        Map<RuleCode, ConfigSnapshot.RuleConfigEntry> rules = new EnumMap<>(RuleCode.class);
        rules.put(RuleCode.HIGH_VALUE, new ConfigSnapshot.RuleConfigEntry(RuleCode.HIGH_VALUE, true, 30, Map.of()));
        rules.put(RuleCode.REPEATED_TXN, new ConfigSnapshot.RuleConfigEntry(RuleCode.REPEATED_TXN, false, 25, Map.of()));
        rules.put(RuleCode.UNUSUAL_SPENDING, new ConfigSnapshot.RuleConfigEntry(RuleCode.UNUSUAL_SPENDING, true, 20, Map.of()));
        rules.put(RuleCode.UNUSUAL_LOCATION, new ConfigSnapshot.RuleConfigEntry(RuleCode.UNUSUAL_LOCATION, false, 15, Map.of()));
        rules.put(RuleCode.HIGH_FREQUENCY, new ConfigSnapshot.RuleConfigEntry(RuleCode.HIGH_FREQUENCY, true, 10, Map.of()));

        RuleContext ctx = new RuleContext(
                new CandidateTransaction(
                        CUSTOMER_ID, new BigDecimal("100.00"), "Shop", "shop", "UPI",
                        "Chennai", "chennai", NOW),
                new CustomerSnapshot(CUSTOMER_ID, "Chennai", "chennai"),
                new ConfigSnapshot(rules, 30, 60),
                new FakeTransactionHistoryPort(List.of()),
                NOW);

        List<RuleResult> results = engine.evaluate(ctx);

        assertThat(evaluatedOrder).containsExactly(
                RuleCode.HIGH_VALUE,
                RuleCode.UNUSUAL_SPENDING,
                RuleCode.HIGH_FREQUENCY);
        assertThat(results).extracting(RuleResult::code).containsExactlyElementsOf(evaluatedOrder);
    }

    private static FraudRule stubRule(RuleCode code, List<RuleCode> evaluatedOrder) {
        return new FraudRule() {
            @Override
            public RuleCode code() {
                return code;
            }

            @Override
            public RuleResult evaluate(RuleContext ctx) {
                evaluatedOrder.add(code);
                return new RuleResult(code, false, null, "summary", Map.of());
            }
        };
    }
}
