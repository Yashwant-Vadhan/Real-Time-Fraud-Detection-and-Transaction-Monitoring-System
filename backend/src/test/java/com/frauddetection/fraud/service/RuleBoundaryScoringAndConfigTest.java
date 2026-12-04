package com.frauddetection.fraud.service;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.common.util.TextNormalizer;
import com.frauddetection.fraud.domain.CandidateTransaction;
import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.CustomerSnapshot;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleResult;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.ScreeningTransactionStatus;
import com.frauddetection.risk.service.RiskClassifier;
import com.frauddetection.risk.service.RiskScoringEngine;
import com.frauddetection.risk.service.TransactionStatusMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Independent unit boundary and edge-case test suite covering TECH_RULES §10.3 rules,
 * scoring/threshold boundaries, and RuleConfigValidator ranges (T3-017).
 */
class RuleBoundaryScoringAndConfigTest {

    private static final Instant NOW = Instant.parse("2026-12-04T09:00:00Z");

    private final HighValueRule highValueRule = new HighValueRule();
    private final RepeatedTxnRule repeatedTxnRule = new RepeatedTxnRule();
    private final UnusualSpendingRule unusualSpendingRule = new UnusualSpendingRule();
    private final UnusualLocationRule unusualLocationRule = new UnusualLocationRule();
    private final HighFrequencyRule highFrequencyRule = new HighFrequencyRule();
    private final FraudRuleEngine engine = new FraudRuleEngine(List.of(
            highValueRule, repeatedTxnRule, unusualSpendingRule, unusualLocationRule, highFrequencyRule));
    private final RiskScoringEngine scoringEngine = new RiskScoringEngine();
    private final RiskClassifier classifier = new RiskClassifier();
    private final TransactionStatusMapper statusMapper = new TransactionStatusMapper();
    private final RuleConfigValidator configValidator = new RuleConfigValidator();

    @Test
    void highValueStrictComparisonAtAbsoluteLimitAndCustomerHistoryMaxFactor() {
        UUID customerId = UUID.randomUUID();
        HistoryBuilder emptyHistory = new HistoryBuilder(customerId);
        ConfigSnapshot defaults = defaultConfig();

        // Exact absolute limit 50000.00 -> NO trigger; 50000.01 -> triggers
        assertThat(highValueRule.evaluate(ctx(customerId, "50000.00", "Shop", "Chennai", defaults, emptyHistory.build()))
                .triggered()).isFalse();
        assertThat(highValueRule.evaluate(ctx(customerId, "50000.01", "Shop", "Chennai", defaults, emptyHistory.build()))
                .triggered()).isTrue();

        // 4 approved txns (< minHistoryCount 5) with max 10000 -> customer basis inactive at 15000.01
        HistoryBuilder fourApproved = new HistoryBuilder(customerId);
        for (int i = 0; i < 4; i++) {
            fourApproved.add("10000.00", "shop", "chennai", true, NOW.minusSeconds(100L + i));
        }
        assertThat(highValueRule.evaluate(ctx(customerId, "15000.01", "Shop", "Chennai", defaults, fourApproved.build()))
                .triggered()).isFalse();

        // 5 approved txns (== minHistoryCount) with max 10000 -> 15000.00 NO trigger, 15000.01 triggers
        fourApproved.add("10000.00", "shop", "chennai", true, NOW.minusSeconds(200));
        assertThat(highValueRule.evaluate(ctx(customerId, "15000.00", "Shop", "Chennai", defaults, fourApproved.build()))
                .triggered()).isFalse();
        assertThat(highValueRule.evaluate(ctx(customerId, "15000.01", "Shop", "Chennai", defaults, fourApproved.build()))
                .triggered()).isTrue();
    }

    @Test
    void repeatedTxnWindowExactMillisecondToleranceZeroVsNonZeroAndCountBoundary() {
        UUID customerId = UUID.randomUUID();
        ConfigSnapshot defaults = defaultConfig();

        // 2 prior at exact window boundary (now - 300s) + current = 3 == repeatCount -> triggers
        HistoryBuilder exactBoundary = new HistoryBuilder(customerId)
                .add("500.00", "coffee corner", "chennai", true, NOW.minusSeconds(300))
                .add("500.00", "coffee corner", "chennai", false, NOW.minusSeconds(10));
        assertThat(repeatedTxnRule.evaluate(
                ctx(customerId, "500.00", "  COFFEE   Corner ", "Chennai", defaults, exactBoundary.build()))
                .triggered()).isTrue();

        // Move one of the two 1 ms outside window -> count becomes 2 < 3 -> NO trigger
        HistoryBuilder oneMsOlder = new HistoryBuilder(customerId)
                .add("500.00", "coffee corner", "chennai", true, NOW.minusSeconds(300).minusMillis(1))
                .add("500.00", "coffee corner", "chennai", true, NOW.minusSeconds(10));
        assertThat(repeatedTxnRule.evaluate(ctx(customerId, "500.00", "Coffee Corner", "Chennai", defaults, oneMsOlder.build()))
                .triggered()).isFalse();

        // Tolerance 0%: 500.01 does not match 500.00
        assertThat(repeatedTxnRule.evaluate(ctx(customerId, "500.01", "Coffee Corner", "Chennai", defaults, exactBoundary.build()))
                .triggered()).isFalse();

        // Tolerance 5%: candidate 1000.00 allows [950.00, 1050.00]; 950.00 & 1050.00 match, 949.99 does not
        ConfigSnapshot fivePctTolerance = withRuleParams(defaults, RuleCode.REPEATED_TXN, Map.of(
                "repeatCount", 3,
                "windowSeconds", 300,
                "amountTolerancePercent", 5.0));
        HistoryBuilder tolHistory = new HistoryBuilder(customerId)
                .add("950.00", "cafe", "chennai", true, NOW.minusSeconds(30))
                .add("1050.00", "cafe", "chennai", true, NOW.minusSeconds(20));
        assertThat(repeatedTxnRule.evaluate(ctx(customerId, "1000.00", "Cafe", "Chennai", fivePctTolerance, tolHistory.build()))
                .triggered()).isTrue();

        HistoryBuilder outsideTolHistory = new HistoryBuilder(customerId)
                .add("949.99", "cafe", "chennai", true, NOW.minusSeconds(30))
                .add("1050.00", "cafe", "chennai", true, NOW.minusSeconds(20));
        assertThat(repeatedTxnRule.evaluate(
                ctx(customerId, "1000.00", "Cafe", "Chennai", fivePctTolerance, outsideTolHistory.build()))
                .triggered()).isFalse();
    }

    @Test
    void unusualSpendingInsufficientHistoryFallbackExactMinHistoryAndEvenMedianHalfUpRounding() {
        UUID customerId = UUID.randomUUID();
        ConfigSnapshot defaults = defaultConfig();

        // 4 approved (< 5) -> fallbackThreshold 20000.00 exact NO trigger, 20000.01 triggers
        HistoryBuilder fourHistory = new HistoryBuilder(customerId);
        for (int i = 0; i < 4; i++) {
            fourHistory.add("100.00", "shop", "chennai", true, NOW.minusSeconds(100L + i));
        }
        assertThat(unusualSpendingRule.evaluate(ctx(customerId, "20000.00", "Shop", "Chennai", defaults, fourHistory.build()))
                .triggered()).isFalse();
        assertThat(unusualSpendingRule.evaluate(ctx(customerId, "20000.01", "Shop", "Chennai", defaults, fourHistory.build()))
                .triggered()).isTrue();

        // 5 approved (== minHistoryCount): median = 100.00, 3x = 300.00 -> 300.00 NO trigger, 300.01 triggers
        fourHistory.add("100.00", "shop", "chennai", true, NOW.minusSeconds(200));
        assertThat(unusualSpendingRule.evaluate(ctx(customerId, "300.00", "Shop", "Chennai", defaults, fourHistory.build()))
                .triggered()).isFalse();
        assertThat(unusualSpendingRule.evaluate(ctx(customerId, "300.01", "Shop", "Chennai", defaults, fourHistory.build()))
                .triggered()).isTrue();

        // Even count (6): sorted middle values 100.01 & 100.02 -> avg 100.015 -> HALF_UP 100.02; 3x = 300.06
        HistoryBuilder evenHistory = new HistoryBuilder(customerId);
        List<String> amounts = List.of("50.00", "80.00", "100.01", "100.02", "500.00", "900.00");
        for (int i = 0; i < amounts.size(); i++) {
            evenHistory.add(amounts.get(i), "shop", "chennai", true, NOW.minusSeconds(100L + i));
        }
        assertThat(unusualSpendingRule.evaluate(ctx(customerId, "300.06", "Shop", "Chennai", defaults, evenHistory.build()))
                .triggered()).isFalse();
        assertThat(unusualSpendingRule.evaluate(ctx(customerId, "300.07", "Shop", "Chennai", defaults, evenHistory.build()))
                .triggered()).isTrue();
    }

    @Test
    void unusualLocationAndHighFrequencyBoundaries() {
        UUID customerId = UUID.randomUUID();
        ConfigSnapshot defaults = defaultConfig();

        HistoryBuilder locHistory = new HistoryBuilder(customerId)
                .add("200.00", "shop", "mumbai", true, NOW.minusSeconds(100))
                .add("200.00", "shop", "dubai", false, NOW.minusSeconds(50));

        // Registered location normalized ("  CHENNAI ") -> known
        assertThat(unusualLocationRule.evaluate(ctx(customerId, "200.00", "Shop", "  CHENNAI ", defaults, locHistory.build()))
                .triggered()).isFalse();
        // Approved historical location -> known
        assertThat(unusualLocationRule.evaluate(ctx(customerId, "200.00", "Shop", "Mumbai", defaults, locHistory.build()))
                .triggered()).isFalse();
        // Blocked historical location -> NOT in known set -> triggers
        assertThat(unusualLocationRule.evaluate(ctx(customerId, "200.00", "Shop", "Dubai", defaults, locHistory.build()))
                .triggered()).isTrue();

        // High frequency: 4 prior + current = 5 == maxTransactions -> NO trigger; 5 prior + current = 6 -> triggers
        HistoryBuilder freqHistory = new HistoryBuilder(customerId);
        for (int i = 0; i < 4; i++) {
            freqHistory.add("100.00", "m" + i, "chennai", true, NOW.minusSeconds(600));
        }
        assertThat(highFrequencyRule.evaluate(ctx(customerId, "100.00", "New", "Chennai", defaults, freqHistory.build()))
                .triggered()).isFalse();

        // Add 5th transaction 1 ms outside window -> still 4 + 1 = 5 -> NO trigger
        freqHistory.add("100.00", "old", "chennai", true, NOW.minusSeconds(600).minusMillis(1));
        assertThat(highFrequencyRule.evaluate(ctx(customerId, "100.00", "New", "Chennai", defaults, freqHistory.build()))
                .triggered()).isFalse();

        // Add 5th transaction inside window (even BLOCKED) -> 5 + 1 = 6 > 5 -> triggers
        freqHistory.add("100.00", "blocked", "chennai", false, NOW.minusSeconds(1));
        assertThat(highFrequencyRule.evaluate(ctx(customerId, "100.00", "New", "Chennai", defaults, freqHistory.build()))
                .triggered()).isTrue();
    }

    @Test
    void disabledRuleNeverScoresWeightsCapAt100AndThresholdBoundariesMapCorrectly() {
        UUID customerId = UUID.randomUUID();
        ConfigSnapshot disabledHighValue = withRuleEnabled(defaultConfig(), RuleCode.HIGH_VALUE, false);
        FakeTransactionHistoryPort history = new FakeTransactionHistoryPort(List.of());

        List<RuleResult> results = engine.evaluate(
                ctx(customerId, "80000.00", "Jewel Palace", "Chennai", disabledHighValue, history));
        assertThat(results).extracting(RuleResult::code).doesNotContain(RuleCode.HIGH_VALUE);

        // Even if a synthetic triggered result for a disabled rule reaches RiskScoringEngine, it is ignored
        RiskScoringEngine.ScoreResult disabledScore = scoringEngine.score(
                List.of(new RuleResult(RuleCode.HIGH_VALUE, true, "r", "s", Map.of())),
                disabledHighValue);
        assertThat(disabledScore.rawScore()).isZero();
        assertThat(disabledScore.riskScore()).isZero();

        // Weights summing > 100 cap riskScore at 100 while preserving rawScore
        ConfigSnapshot heavyWeights = withWeights(defaultConfig(), Map.of(
                RuleCode.HIGH_VALUE, 60,
                RuleCode.REPEATED_TXN, 50,
                RuleCode.UNUSUAL_SPENDING, 40));
        RiskScoringEngine.ScoreResult capped = scoringEngine.score(List.of(
                new RuleResult(RuleCode.HIGH_VALUE, true, "r", "s", Map.of()),
                new RuleResult(RuleCode.REPEATED_TXN, true, "r", "s", Map.of()),
                new RuleResult(RuleCode.UNUSUAL_SPENDING, true, "r", "s", Map.of())
        ), heavyWeights);
        assertThat(capped.rawScore()).isEqualTo(150);
        assertThat(capped.riskScore()).isEqualTo(100);

        // Exact threshold boundaries: 29 -> NORMAL/APPROVED, 30 -> SUSPICIOUS/FLAGGED,
        // 59 -> SUSPICIOUS/FLAGGED, 60 -> HIGH_RISK/BLOCKED
        ConfigSnapshot defaults = defaultConfig();
        assertClassAndStatus(29, defaults, RiskClassification.NORMAL, ScreeningTransactionStatus.APPROVED);
        assertClassAndStatus(30, defaults, RiskClassification.SUSPICIOUS, ScreeningTransactionStatus.FLAGGED);
        assertClassAndStatus(59, defaults, RiskClassification.SUSPICIOUS, ScreeningTransactionStatus.FLAGGED);
        assertClassAndStatus(60, defaults, RiskClassification.HIGH_RISK, ScreeningTransactionStatus.BLOCKED);
    }

    @Test
    void configValidatorChecksEveryMinMaxJustOutsideAndUnknownKey() {
        // HIGH_VALUE valid min/max
        configValidator.validateRuleUpdate(RuleCode.HIGH_VALUE, true, 0, Map.of(
                "absoluteLimit", 1, "customerMaxFactor", 1.0, "minHistoryCount", 1, "historyWindowDays", 1));
        configValidator.validateRuleUpdate(RuleCode.HIGH_VALUE, false, 100, Map.of(
                "absoluteLimit", 10_000_000.00, "customerMaxFactor", 100.0, "minHistoryCount", 100, "historyWindowDays", 365));
        assertInvalidRule(RuleCode.HIGH_VALUE, true, -1, validHighValueParams());
        assertInvalidRule(RuleCode.HIGH_VALUE, true, 101, validHighValueParams());
        assertInvalidRule(RuleCode.HIGH_VALUE, true, 30, put(validHighValueParams(), "absoluteLimit", 0.99));
        assertInvalidRule(RuleCode.HIGH_VALUE, true, 30, put(validHighValueParams(), "absoluteLimit", 10_000_000.01));
        assertInvalidRule(RuleCode.HIGH_VALUE, true, 30, put(validHighValueParams(), "customerMaxFactor", 0.99));
        assertInvalidRule(RuleCode.HIGH_VALUE, true, 30, put(validHighValueParams(), "customerMaxFactor", 100.01));
        assertInvalidRule(RuleCode.HIGH_VALUE, true, 30, put(validHighValueParams(), "minHistoryCount", 0));
        assertInvalidRule(RuleCode.HIGH_VALUE, true, 30, put(validHighValueParams(), "historyWindowDays", 366));
        assertInvalidRule(RuleCode.HIGH_VALUE, true, 30, put(validHighValueParams(), "extraKey", 1));

        // REPEATED_TXN min/max & just outside
        configValidator.validateRuleUpdate(RuleCode.REPEATED_TXN, true, 25, Map.of(
                "repeatCount", 2, "windowSeconds", 10, "amountTolerancePercent", 0.0));
        configValidator.validateRuleUpdate(RuleCode.REPEATED_TXN, true, 25, Map.of(
                "repeatCount", 20, "windowSeconds", 86_400, "amountTolerancePercent", 50.0));
        assertInvalidRule(RuleCode.REPEATED_TXN, true, 25, Map.of(
                "repeatCount", 1, "windowSeconds", 10, "amountTolerancePercent", 0.0));
        assertInvalidRule(RuleCode.REPEATED_TXN, true, 25, Map.of(
                "repeatCount", 21, "windowSeconds", 10, "amountTolerancePercent", 0.0));
        assertInvalidRule(RuleCode.REPEATED_TXN, true, 25, Map.of(
                "repeatCount", 3, "windowSeconds", 9, "amountTolerancePercent", 0.0));
        assertInvalidRule(RuleCode.REPEATED_TXN, true, 25, Map.of(
                "repeatCount", 3, "windowSeconds", 86_401, "amountTolerancePercent", 0.0));
        assertInvalidRule(RuleCode.REPEATED_TXN, true, 25, Map.of(
                "repeatCount", 3, "windowSeconds", 300, "amountTolerancePercent", 50.01));

        // UNUSUAL_SPENDING min/max & baselineMaxSamples < minHistoryCount
        configValidator.validateRuleUpdate(RuleCode.UNUSUAL_SPENDING, true, 20, Map.of(
                "deviationMultiplier", 1.0, "minHistoryCount", 1, "baselineWindowDays", 1,
                "baselineMaxSamples", 5, "fallbackThreshold", 1));
        configValidator.validateRuleUpdate(RuleCode.UNUSUAL_SPENDING, true, 20, Map.of(
                "deviationMultiplier", 100.0, "minHistoryCount", 100, "baselineWindowDays", 365,
                "baselineMaxSamples", 1_000, "fallbackThreshold", 10_000_000.00));
        assertInvalidRule(RuleCode.UNUSUAL_SPENDING, true, 20, Map.of(
                "deviationMultiplier", 3.0, "minHistoryCount", 10, "baselineWindowDays", 90,
                "baselineMaxSamples", 9, "fallbackThreshold", 20_000));

        // UNUSUAL_LOCATION & HIGH_FREQUENCY
        configValidator.validateRuleUpdate(RuleCode.UNUSUAL_LOCATION, true, 15, Map.of("lookbackDays", 1));
        configValidator.validateRuleUpdate(RuleCode.UNUSUAL_LOCATION, true, 15, Map.of("lookbackDays", 730));
        assertInvalidRule(RuleCode.UNUSUAL_LOCATION, true, 15, Map.of("lookbackDays", 0));
        assertInvalidRule(RuleCode.UNUSUAL_LOCATION, true, 15, Map.of("lookbackDays", 731));

        configValidator.validateRuleUpdate(RuleCode.HIGH_FREQUENCY, true, 10, Map.of(
                "maxTransactions", 1, "windowSeconds", 10));
        configValidator.validateRuleUpdate(RuleCode.HIGH_FREQUENCY, true, 10, Map.of(
                "maxTransactions", 100, "windowSeconds", 86_400));
        assertInvalidRule(RuleCode.HIGH_FREQUENCY, true, 10, Map.of("maxTransactions", 0, "windowSeconds", 60));
        assertInvalidRule(RuleCode.HIGH_FREQUENCY, true, 10, Map.of("maxTransactions", 101, "windowSeconds", 60));

        // Classification thresholds
        configValidator.validateThresholds(1, 2);
        configValidator.validateThresholds(99, 100);
        assertInvalidThresholds(0, 60);
        assertInvalidThresholds(30, 30);
        assertInvalidThresholds(60, 50);
        assertInvalidThresholds(30, 101);
    }

    private void assertClassAndStatus(
            int score,
            ConfigSnapshot config,
            RiskClassification expectedClass,
            ScreeningTransactionStatus expectedStatus) {
        RiskClassification actualClass = classifier.classify(score, config);
        assertThat(actualClass).isEqualTo(expectedClass);
        assertThat(statusMapper.map(actualClass)).isEqualTo(expectedStatus);
    }

    private void assertInvalidRule(RuleCode code, Boolean enabled, Integer weight, Map<String, Object> params) {
        assertThatThrownBy(() -> configValidator.validateRuleUpdate(code, enabled, weight, params))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    private void assertInvalidThresholds(Integer suspiciousMin, Integer highRiskMin) {
        assertThatThrownBy(() -> configValidator.validateThresholds(suspiciousMin, highRiskMin))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    private static Map<String, Object> validHighValueParams() {
        return Map.of("absoluteLimit", 50000.00, "customerMaxFactor", 1.5, "minHistoryCount", 5, "historyWindowDays", 90);
    }

    private static Map<String, Object> put(Map<String, Object> base, String key, Object value) {
        Map<String, Object> copy = new HashMap<>(base);
        copy.put(key, value);
        return copy;
    }

    private static RuleContext ctx(
            UUID customerId,
            String amount,
            String merchant,
            String location,
            ConfigSnapshot config,
            FakeTransactionHistoryPort history) {
        CandidateTransaction tx = new CandidateTransaction(
                customerId,
                new BigDecimal(amount),
                merchant,
                TextNormalizer.normalize(merchant),
                "UPI",
                location,
                TextNormalizer.normalize(location),
                NOW);
        CustomerSnapshot customer = new CustomerSnapshot(customerId, "Chennai", "chennai");
        return new RuleContext(tx, customer, config, history, NOW);
    }

    private static ConfigSnapshot defaultConfig() {
        Map<RuleCode, ConfigSnapshot.RuleConfigEntry> map = new EnumMap<>(RuleCode.class);
        map.put(RuleCode.HIGH_VALUE, new ConfigSnapshot.RuleConfigEntry(RuleCode.HIGH_VALUE, true, 30, Map.of(
                "absoluteLimit", 50000.00, "customerMaxFactor", 1.5, "minHistoryCount", 5, "historyWindowDays", 90)));
        map.put(RuleCode.REPEATED_TXN, new ConfigSnapshot.RuleConfigEntry(RuleCode.REPEATED_TXN, true, 25, Map.of(
                "repeatCount", 3, "windowSeconds", 300, "amountTolerancePercent", 0.0)));
        map.put(RuleCode.UNUSUAL_SPENDING, new ConfigSnapshot.RuleConfigEntry(RuleCode.UNUSUAL_SPENDING, true, 20, Map.of(
                "deviationMultiplier", 3.0, "minHistoryCount", 5, "baselineWindowDays", 90,
                "baselineMaxSamples", 100, "fallbackThreshold", 20000.00)));
        map.put(RuleCode.UNUSUAL_LOCATION, new ConfigSnapshot.RuleConfigEntry(RuleCode.UNUSUAL_LOCATION, true, 15, Map.of(
                "lookbackDays", 180)));
        map.put(RuleCode.HIGH_FREQUENCY, new ConfigSnapshot.RuleConfigEntry(RuleCode.HIGH_FREQUENCY, true, 10, Map.of(
                "maxTransactions", 5, "windowSeconds", 600)));
        return new ConfigSnapshot(map, 30, 60);
    }

    private static ConfigSnapshot withRuleEnabled(ConfigSnapshot base, RuleCode code, boolean enabled) {
        Map<RuleCode, ConfigSnapshot.RuleConfigEntry> map = new EnumMap<>(base.rules());
        ConfigSnapshot.RuleConfigEntry existing = map.get(code);
        map.put(code, new ConfigSnapshot.RuleConfigEntry(code, enabled, existing.weight(), existing.params()));
        return new ConfigSnapshot(map, base.thresholds());
    }

    private static ConfigSnapshot withRuleParams(ConfigSnapshot base, RuleCode code, Map<String, Object> params) {
        Map<RuleCode, ConfigSnapshot.RuleConfigEntry> map = new EnumMap<>(base.rules());
        ConfigSnapshot.RuleConfigEntry existing = map.get(code);
        map.put(code, new ConfigSnapshot.RuleConfigEntry(code, existing.enabled(), existing.weight(), params));
        return new ConfigSnapshot(map, base.thresholds());
    }

    private static ConfigSnapshot withWeights(ConfigSnapshot base, Map<RuleCode, Integer> overrides) {
        Map<RuleCode, ConfigSnapshot.RuleConfigEntry> map = new EnumMap<>(base.rules());
        for (Map.Entry<RuleCode, Integer> entry : overrides.entrySet()) {
            ConfigSnapshot.RuleConfigEntry existing = map.get(entry.getKey());
            map.put(entry.getKey(), new ConfigSnapshot.RuleConfigEntry(
                    entry.getKey(), existing.enabled(), entry.getValue(), existing.params()));
        }
        return new ConfigSnapshot(map, base.thresholds());
    }

    private static final class HistoryBuilder {
        private final UUID customerId;
        private final List<FakeTransactionHistoryPort.StoredTx> rows = new ArrayList<>();

        HistoryBuilder(UUID customerId) {
            this.customerId = customerId;
        }

        HistoryBuilder add(String amount, String merchantNormalized, String locationNormalized, boolean approved, Instant ts) {
            rows.add(new FakeTransactionHistoryPort.StoredTx(
                    customerId, new BigDecimal(amount), merchantNormalized, locationNormalized, approved, ts));
            return this;
        }

        FakeTransactionHistoryPort build() {
            return new FakeTransactionHistoryPort(rows);
        }
    }
}
