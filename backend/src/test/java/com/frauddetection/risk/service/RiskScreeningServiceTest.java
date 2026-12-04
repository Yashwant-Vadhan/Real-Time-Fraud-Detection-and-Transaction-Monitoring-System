package com.frauddetection.risk.service;

import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleMetadata;
import com.frauddetection.fraud.domain.RuleResult;
import com.frauddetection.fraud.domain.TransactionHistoryPort;
import com.frauddetection.fraud.service.FraudRuleConfigReader;
import com.frauddetection.fraud.service.FraudRuleEngine;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.ScreeningTransactionStatus;
import com.frauddetection.risk.domain.TriggeredRuleSnapshot;
import com.frauddetection.risk.dto.RiskAssessmentView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RiskScreeningServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

    @Mock
    private FraudRuleConfigReader configReader;

    @Mock
    private FraudRuleEngine fraudRuleEngine;

    @Mock
    private TransactionHistoryPort historyPort;

    @Mock
    private RiskAssessmentService riskAssessmentService;

    private RiskScreeningService screeningService;

    @BeforeEach
    void setUp() {
        screeningService = new RiskScreeningService(
                configReader,
                fraudRuleEngine,
                new RiskScoringEngine(),
                new RiskClassifier(),
                new TransactionStatusMapper(),
                new ExplanationBuilder(),
                historyPort,
                riskAssessmentService);
    }

    @Test
    void screensNormalTransactionWithFullConfigSnapshot() {
        ConfigSnapshot config = defaultConfig();
        when(configReader.readSnapshot()).thenReturn(config);
        when(fraudRuleEngine.evaluate(any())).thenReturn(List.of(
                new RuleResult(RuleCode.HIGH_VALUE, false, null, RuleMetadata.customerSummary(RuleCode.HIGH_VALUE), Map.of())));

        RiskScreeningService.ScreeningOutcome outcome = screeningService.screen(sampleRequest());

        assertThat(outcome.riskScore()).isZero();
        assertThat(outcome.rawScore()).isZero();
        assertThat(outcome.classification()).isEqualTo(RiskClassification.NORMAL);
        assertThat(outcome.status()).isEqualTo(ScreeningTransactionStatus.APPROVED);
        assertThat(outcome.triggeredRules()).isEmpty();
        assertThat(outcome.explanation()).contains("Risk score 0/100 (NORMAL); status APPROVED. No rules triggered.");
        assertThat(outcome.explanation()).contains(ExplanationBuilder.INDICATOR_NOTE);

        AssessmentConfigSnapshot snap = outcome.configSnapshot();
        assertThat(snap.thresholds().suspiciousMin()).isEqualTo(30);
        assertThat(snap.thresholds().highRiskMin()).isEqualTo(60);
        assertThat(snap.rules().highValue().weight()).isEqualTo(30);
        assertThat(snap.rules().highValue().params().absoluteLimit()).isEqualByComparingTo("50000.00");
        assertThat(snap.rules().repeatedTxn().params().repeatCount()).isEqualTo(3);
        assertThat(snap.rules().unusualSpending().params().fallbackThreshold()).isEqualByComparingTo("25000.00");
        assertThat(snap.rules().unusualLocation().params().lookbackDays()).isEqualTo(90);
        assertThat(snap.rules().highFrequency().params().maxTransactions()).isEqualTo(5);
    }

    @Test
    void screensMultiRuleOverflowCapsScoreAndMapsAllEvidenceTypes() {
        ConfigSnapshot config = defaultConfig();
        when(configReader.readSnapshot()).thenReturn(config);
        when(fraudRuleEngine.evaluate(any())).thenReturn(List.of(
                new RuleResult(
                        RuleCode.HIGH_VALUE,
                        true,
                        "Amount ₹120,000.00 exceeds the absolute limit ₹50,000.00.",
                        RuleMetadata.customerSummary(RuleCode.HIGH_VALUE),
                        Map.of(
                                "amount", "120000.00",
                                "absoluteLimit", "50000.00",
                                "basis", List.of("ABSOLUTE_LIMIT"),
                                "historyCount", 0)),
                new RuleResult(
                        RuleCode.REPEATED_TXN,
                        true,
                        "3 similar transactions to 'Store' within 300s (threshold 3).",
                        RuleMetadata.customerSummary(RuleCode.REPEATED_TXN),
                        Map.of(
                                "count", 3,
                                "repeatCount", 3,
                                "windowSeconds", 300,
                                "amountTolerancePercent", "5")),
                new RuleResult(
                        RuleCode.UNUSUAL_SPENDING,
                        true,
                        "Amount ₹120,000.00 exceeds the fallback spending threshold ₹25,000.00.",
                        RuleMetadata.customerSummary(RuleCode.UNUSUAL_SPENDING),
                        Map.of(
                                "amount", "120000.00",
                                "historyCount", 2,
                                "basis", "FALLBACK",
                                "fallbackThreshold", "25000.00")),
                new RuleResult(
                        RuleCode.UNUSUAL_LOCATION,
                        true,
                        "Transaction location 'Dubai' is not in known locations.",
                        RuleMetadata.customerSummary(RuleCode.UNUSUAL_LOCATION),
                        Map.of(
                                "location", "Dubai",
                                "knownLocations", List.of("chennai"),
                                "lookbackDays", 90)),
                new RuleResult(
                        RuleCode.HIGH_FREQUENCY,
                        true,
                        "6 transactions within 600s exceeds the maximum of 5.",
                        RuleMetadata.customerSummary(RuleCode.HIGH_FREQUENCY),
                        Map.of(
                                "observedCount", 6,
                                "maxTransactions", 5,
                                "windowSeconds", 600))));

        RiskScreeningService.ScreeningOutcome outcome = screeningService.screen(sampleRequest());

        assertThat(outcome.rawScore()).isEqualTo(120);
        assertThat(outcome.riskScore()).isEqualTo(100);
        assertThat(outcome.classification()).isEqualTo(RiskClassification.HIGH_RISK);
        assertThat(outcome.status()).isEqualTo(ScreeningTransactionStatus.BLOCKED);
        assertThat(outcome.explanation()).contains("(raw 120, capped at 100)");
        assertThat(outcome.triggeredRules()).hasSize(5);

        TriggeredRuleSnapshot highVal = outcome.triggeredRules().get(0);
        assertThat(highVal.ruleCode()).isEqualTo("HIGH_VALUE");
        assertThat(highVal.ruleName()).isEqualTo("High-value transaction");
        assertThat(highVal.weight()).isEqualTo(30);
        assertThat(highVal.contribution()).isEqualTo(30);
        assertThat(highVal.evidence().basis()).containsExactly("ABSOLUTE_LIMIT");

        TriggeredRuleSnapshot repeated = outcome.triggeredRules().get(1);
        assertThat(repeated.evidence().observedCount()).isEqualTo(3);
        assertThat(repeated.evidence().repeatCount()).isEqualTo(3);

        TriggeredRuleSnapshot spending = outcome.triggeredRules().get(2);
        assertThat(spending.evidence().basis()).containsExactly("FALLBACK");
        assertThat(spending.evidence().fallbackThreshold()).isEqualTo("25000.00");

        TriggeredRuleSnapshot location = outcome.triggeredRules().get(3);
        assertThat(location.evidence().location()).isEqualTo("Dubai");
        assertThat(location.evidence().knownLocations()).containsExactly("chennai");

        TriggeredRuleSnapshot freq = outcome.triggeredRules().get(4);
        assertThat(freq.evidence().observedCount()).isEqualTo(6);
        assertThat(freq.evidence().maxTransactions()).isEqualTo(5);
    }

    @Test
    void persistAssessmentDelegatesAllFieldsToRiskAssessmentService() {
        ConfigSnapshot config = defaultConfig();
        when(configReader.readSnapshot()).thenReturn(config);
        when(fraudRuleEngine.evaluate(any())).thenReturn(List.of());
        RiskScreeningService.ScreeningOutcome outcome = screeningService.screen(sampleRequest());

        UUID txId = UUID.randomUUID();
        RiskAssessmentView expected = new RiskAssessmentView(0, null, "NORMAL", null, List.of(), NOW, null);
        when(riskAssessmentService.recordAssessment(
                eq(txId), eq(0), eq(0), eq("NORMAL"), eq(List.of()),
                eq(outcome.explanation()), eq(outcome.configSnapshot()), eq(NOW)))
                .thenReturn(expected);

        RiskAssessmentView actual = screeningService.persistAssessment(txId, outcome);

        assertThat(actual).isSameAs(expected);
        verify(riskAssessmentService).recordAssessment(
                txId, 0, 0, "NORMAL", List.of(), outcome.explanation(), outcome.configSnapshot(), NOW);
    }

    private static RiskScreeningService.ScreeningRequest sampleRequest() {
        return new RiskScreeningService.ScreeningRequest(
                UUID.randomUUID(),
                "Chennai",
                "chennai",
                new BigDecimal("1500.00"),
                "Metro Mart",
                "metro mart",
                "UPI",
                "Chennai",
                "chennai",
                NOW);
    }

    private static ConfigSnapshot defaultConfig() {
        Map<RuleCode, ConfigSnapshot.RuleConfigEntry> rules = new EnumMap<>(RuleCode.class);
        rules.put(RuleCode.HIGH_VALUE, new ConfigSnapshot.RuleConfigEntry(
                RuleCode.HIGH_VALUE, true, 30, Map.of(
                        "absoluteLimit", new BigDecimal("50000.00"),
                        "customerMaxFactor", new BigDecimal("3.0"),
                        "minHistoryCount", 3,
                        "historyWindowDays", 90)));
        rules.put(RuleCode.REPEATED_TXN, new ConfigSnapshot.RuleConfigEntry(
                RuleCode.REPEATED_TXN, true, 25, Map.of(
                        "repeatCount", 3,
                        "windowSeconds", 300,
                        "amountTolerancePercent", new BigDecimal("5"))));
        rules.put(RuleCode.UNUSUAL_SPENDING, new ConfigSnapshot.RuleConfigEntry(
                RuleCode.UNUSUAL_SPENDING, true, 20, Map.of(
                        "deviationMultiplier", new BigDecimal("3.0"),
                        "minHistoryCount", 5,
                        "baselineWindowDays", 90,
                        "baselineMaxSamples", 100,
                        "fallbackThreshold", new BigDecimal("25000.00"))));
        rules.put(RuleCode.UNUSUAL_LOCATION, new ConfigSnapshot.RuleConfigEntry(
                RuleCode.UNUSUAL_LOCATION, true, 25, Map.of(
                        "lookbackDays", 90)));
        rules.put(RuleCode.HIGH_FREQUENCY, new ConfigSnapshot.RuleConfigEntry(
                RuleCode.HIGH_FREQUENCY, true, 20, Map.of(
                        "maxTransactions", 5,
                        "windowSeconds", 600)));
        return new ConfigSnapshot(rules, 30, 60);
    }
}
