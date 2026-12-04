package com.frauddetection.risk.service;

import com.frauddetection.fraud.domain.CandidateTransaction;
import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.CustomerSnapshot;
import com.frauddetection.fraud.domain.HistoryEntry;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleMetadata;
import com.frauddetection.fraud.domain.RuleResult;
import com.frauddetection.fraud.domain.TransactionHistoryPort;
import com.frauddetection.fraud.service.FraudRuleEngine;
import com.frauddetection.fraud.service.HighFrequencyRule;
import com.frauddetection.fraud.service.HighValueRule;
import com.frauddetection.fraud.service.RepeatedTxnRule;
import com.frauddetection.fraud.service.UnusualLocationRule;
import com.frauddetection.fraud.service.UnusualSpendingRule;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.ScreeningTransactionStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Validates every PRD §6 worked example (15, 30, 45, 75, 100, 35, and non-triggering singles)
 * plus end-to-end evaluation through {@link FraudRuleEngine} with a fake history port.
 */
class ScoringValidationTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");
    private static final UUID CUSTOMER_ID = UUID.randomUUID();

    private final RiskScoringEngine scoringEngine = new RiskScoringEngine();
    private final RiskClassifier classifier = new RiskClassifier();
    private final TransactionStatusMapper statusMapper = new TransactionStatusMapper();
    private final ExplanationBuilder explanationBuilder = new ExplanationBuilder();

    @Test
    void workedExample15_unusualLocationAloneIsNormalAndApproved() {
        assertWorkedOutcome(Set.of(RuleCode.UNUSUAL_LOCATION), 15, RiskClassification.NORMAL, ScreeningTransactionStatus.APPROVED);
    }

    @Test
    void workedExample30_highValueAloneIsSuspiciousAndFlagged() {
        assertWorkedOutcome(Set.of(RuleCode.HIGH_VALUE), 30, RiskClassification.SUSPICIOUS, ScreeningTransactionStatus.FLAGGED);
    }

    @Test
    void workedExample45_highValuePlusUnusualLocationIsSuspiciousAndFlagged() {
        assertWorkedOutcome(
                Set.of(RuleCode.HIGH_VALUE, RuleCode.UNUSUAL_LOCATION),
                45,
                RiskClassification.SUSPICIOUS,
                ScreeningTransactionStatus.FLAGGED);
    }

    @Test
    void workedExample75_highValuePlusRepeatedPlusUnusualSpendingIsHighRiskAndBlocked() {
        assertWorkedOutcome(
                Set.of(RuleCode.HIGH_VALUE, RuleCode.REPEATED_TXN, RuleCode.UNUSUAL_SPENDING),
                75,
                RiskClassification.HIGH_RISK,
                ScreeningTransactionStatus.BLOCKED);
    }

    @Test
    void workedExample100_allFiveRulesEqual100HighRiskAndBlocked() {
        assertWorkedOutcome(
                Set.of(RuleCode.values()),
                100,
                RiskClassification.HIGH_RISK,
                ScreeningTransactionStatus.BLOCKED);
    }

    @Test
    void workedExample35_repeatedPlusHighFrequencyIsSuspiciousAndFlagged() {
        assertWorkedOutcome(
                Set.of(RuleCode.REPEATED_TXN, RuleCode.HIGH_FREQUENCY),
                35,
                RiskClassification.SUSPICIOUS,
                ScreeningTransactionStatus.FLAGGED);
    }

    @Test
    void nonTriggeringSingles_repeated25UnusualSpending20HighFrequency10AreNormalAndApproved() {
        assertWorkedOutcome(Set.of(RuleCode.REPEATED_TXN), 25, RiskClassification.NORMAL, ScreeningTransactionStatus.APPROVED);
        assertWorkedOutcome(Set.of(RuleCode.UNUSUAL_SPENDING), 20, RiskClassification.NORMAL, ScreeningTransactionStatus.APPROVED);
        assertWorkedOutcome(Set.of(RuleCode.HIGH_FREQUENCY), 10, RiskClassification.NORMAL, ScreeningTransactionStatus.APPROVED);
    }

    @Test
    void endToEndEngineWithFakeHistoryTriggersAllFiveRulesAtScore100() {
        FraudRuleEngine engine = new FraudRuleEngine(List.of(
                new HighValueRule(),
                new RepeatedTxnRule(),
                new UnusualSpendingRule(),
                new UnusualLocationRule(),
                new HighFrequencyRule()));

        List<HistoryEntry> entries = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            entries.add(new HistoryEntry(new BigDecimal("60000.00"), "jewel palace", NOW.minusSeconds(60L * (i + 1))));
        }

        TransactionHistoryPort history = new TransactionHistoryPort() {
            @Override
            public int countSince(UUID customerId, Instant since) {
                return 5;
            }

            @Override
            public List<HistoryEntry> entriesSince(UUID customerId, Instant since) {
                return entries;
            }

            @Override
            public List<BigDecimal> approvedAmounts(UUID customerId, Instant since, int limit) {
                return List.of(
                        new BigDecimal("500.00"),
                        new BigDecimal("500.00"),
                        new BigDecimal("500.00"),
                        new BigDecimal("500.00"),
                        new BigDecimal("500.00"));
            }

            @Override
            public Optional<BigDecimal> maxApprovedAmount(UUID customerId, Instant since) {
                return Optional.of(new BigDecimal("1000.00"));
            }

            @Override
            public int countApproved(UUID customerId, Instant since) {
                return 5;
            }

            @Override
            public Set<String> approvedLocations(UUID customerId, Instant since) {
                return Set.of("chennai");
            }
        };

        ConfigSnapshot config = appendixAConfig();
        RuleContext ctx = new RuleContext(
                new CandidateTransaction(
                        CUSTOMER_ID,
                        new BigDecimal("60000.00"),
                        "Jewel Palace",
                        "jewel palace",
                        "CARD",
                        "Dubai",
                        "dubai",
                        NOW),
                new CustomerSnapshot(CUSTOMER_ID, "Chennai", "chennai"),
                config,
                history,
                NOW);

        List<RuleResult> results = engine.evaluate(ctx);
        RiskScoringEngine.ScoreResult score = scoringEngine.score(results, config);
        RiskClassification classification = classifier.classify(score.riskScore(), config);
        ScreeningTransactionStatus status = statusMapper.map(classification);
        String explanation = explanationBuilder.build(score, classification, status);

        assertThat(score.rawScore()).isEqualTo(100);
        assertThat(score.riskScore()).isEqualTo(100);
        assertThat(classification).isEqualTo(RiskClassification.HIGH_RISK);
        assertThat(status).isEqualTo(ScreeningTransactionStatus.BLOCKED);
        assertThat(explanation).contains("Risk score 100/100 (HIGH_RISK); status BLOCKED");
    }

    private void assertWorkedOutcome(
            Set<RuleCode> triggeredCodes,
            int expectedScore,
            RiskClassification expectedClass,
            ScreeningTransactionStatus expectedStatus) {
        ConfigSnapshot config = appendixAConfig();
        List<RuleResult> results = new ArrayList<>();
        for (RuleCode code : RuleCode.values()) {
            boolean triggered = triggeredCodes.contains(code);
            results.add(new RuleResult(
                    code,
                    triggered,
                    triggered ? code.name() + " triggered." : null,
                    RuleMetadata.customerSummary(code),
                    Map.of()));
        }

        RiskScoringEngine.ScoreResult score = scoringEngine.score(results, config);
        RiskClassification classification = classifier.classify(score.riskScore(), config);
        ScreeningTransactionStatus status = statusMapper.map(classification);
        String explanation = explanationBuilder.build(score, classification, status);

        assertThat(score.riskScore()).isEqualTo(expectedScore);
        assertThat(classification).isEqualTo(expectedClass);
        assertThat(status).isEqualTo(expectedStatus);
        assertThat(explanation).contains(ExplanationBuilder.INDICATOR_NOTE);
    }

    private static ConfigSnapshot appendixAConfig() {
        Map<RuleCode, ConfigSnapshot.RuleConfigEntry> rules = new EnumMap<>(RuleCode.class);
        rules.put(RuleCode.HIGH_VALUE, new ConfigSnapshot.RuleConfigEntry(RuleCode.HIGH_VALUE, true, 30, Map.of(
                "absoluteLimit", new BigDecimal("50000.00"),
                "customerMaxFactor", new BigDecimal("1.5"),
                "minHistoryCount", 5,
                "historyWindowDays", 90)));
        rules.put(RuleCode.REPEATED_TXN, new ConfigSnapshot.RuleConfigEntry(RuleCode.REPEATED_TXN, true, 25, Map.of(
                "repeatCount", 3,
                "windowSeconds", 300,
                "amountTolerancePercent", BigDecimal.ZERO)));
        rules.put(RuleCode.UNUSUAL_SPENDING, new ConfigSnapshot.RuleConfigEntry(RuleCode.UNUSUAL_SPENDING, true, 20, Map.of(
                "deviationMultiplier", new BigDecimal("3.0"),
                "minHistoryCount", 5,
                "baselineWindowDays", 90,
                "baselineMaxSamples", 100,
                "fallbackThreshold", new BigDecimal("20000.00"))));
        rules.put(RuleCode.UNUSUAL_LOCATION, new ConfigSnapshot.RuleConfigEntry(RuleCode.UNUSUAL_LOCATION, true, 15, Map.of(
                "lookbackDays", 180)));
        rules.put(RuleCode.HIGH_FREQUENCY, new ConfigSnapshot.RuleConfigEntry(RuleCode.HIGH_FREQUENCY, true, 10, Map.of(
                "maxTransactions", 5,
                "windowSeconds", 600)));
        return new ConfigSnapshot(rules, 30, 60);
    }
}
