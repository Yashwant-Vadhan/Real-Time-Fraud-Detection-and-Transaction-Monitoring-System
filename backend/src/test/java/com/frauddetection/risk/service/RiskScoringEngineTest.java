package com.frauddetection.risk.service;

import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleResult;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RiskScoringEngineTest {

    private final RiskScoringEngine engine = new RiskScoringEngine();

    @Test
    void sumsEnabledTriggeredWeightsCapsAt100AndIgnoresDisabledRules() {
        Map<RuleCode, ConfigSnapshot.RuleConfigEntry> rules = new EnumMap<>(RuleCode.class);
        rules.put(RuleCode.HIGH_VALUE, new ConfigSnapshot.RuleConfigEntry(RuleCode.HIGH_VALUE, true, 40, Map.of()));
        rules.put(RuleCode.REPEATED_TXN, new ConfigSnapshot.RuleConfigEntry(RuleCode.REPEATED_TXN, true, 45, Map.of()));
        rules.put(RuleCode.UNUSUAL_SPENDING, new ConfigSnapshot.RuleConfigEntry(RuleCode.UNUSUAL_SPENDING, true, 30, Map.of()));
        rules.put(RuleCode.UNUSUAL_LOCATION, new ConfigSnapshot.RuleConfigEntry(RuleCode.UNUSUAL_LOCATION, false, 20, Map.of()));
        rules.put(RuleCode.HIGH_FREQUENCY, new ConfigSnapshot.RuleConfigEntry(RuleCode.HIGH_FREQUENCY, true, 10, Map.of()));
        ConfigSnapshot config = new ConfigSnapshot(rules, 30, 60);

        List<RuleResult> results = List.of(
                new RuleResult(RuleCode.HIGH_VALUE, true, "r1", "s1", Map.of()),
                new RuleResult(RuleCode.REPEATED_TXN, true, "r2", "s2", Map.of()),
                new RuleResult(RuleCode.UNUSUAL_SPENDING, true, "r3", "s3", Map.of()),
                new RuleResult(RuleCode.UNUSUAL_LOCATION, true, "r4", "s4", Map.of()),
                new RuleResult(RuleCode.HIGH_FREQUENCY, false, null, null, Map.of()));

        RiskScoringEngine.ScoreResult scoreResult = engine.score(results, config);

        assertThat(scoreResult.rawScore()).isEqualTo(115);
        assertThat(scoreResult.riskScore()).isEqualTo(100);
        assertThat(scoreResult.contributions()).hasSize(3);
        assertThat(scoreResult.contributions())
                .extracting(c -> c.result().code())
                .containsExactly(RuleCode.HIGH_VALUE, RuleCode.REPEATED_TXN, RuleCode.UNUSUAL_SPENDING);
    }
}
