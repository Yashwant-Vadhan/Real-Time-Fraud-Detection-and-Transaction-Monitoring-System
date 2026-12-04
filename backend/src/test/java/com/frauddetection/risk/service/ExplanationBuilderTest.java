package com.frauddetection.risk.service;

import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleMetadata;
import com.frauddetection.fraud.domain.RuleResult;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.ScreeningTransactionStatus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ExplanationBuilderTest {

    private final ExplanationBuilder builder = new ExplanationBuilder();

    @Test
    void buildsZeroOneManyAndCappedExplanationsWithMandatoryNote() {
        String zero = builder.build(
                new RiskScoringEngine.ScoreResult(0, 0, List.of()),
                RiskClassification.NORMAL,
                ScreeningTransactionStatus.APPROVED);
        assertThat(zero).isEqualTo(
                "Risk score 0/100 (NORMAL); status APPROVED. No rules triggered. | "
                        + "Note: this score is a rule-based indicator, not a probability of fraud.");

        RuleResult r1 = new RuleResult(
                RuleCode.HIGH_VALUE, true, "Amount exceeds limit.",
                RuleMetadata.customerSummary(RuleCode.HIGH_VALUE), Map.of());
        String one = builder.build(
                new RiskScoringEngine.ScoreResult(30, 30, List.of(new RiskScoringEngine.RuleContribution(r1, 30, 30))),
                RiskClassification.SUSPICIOUS,
                ScreeningTransactionStatus.FLAGGED);
        assertThat(one).isEqualTo(
                "Risk score 30/100 (SUSPICIOUS); status FLAGGED. Triggered rules: High-value transaction (+30): Amount exceeds limit. | "
                        + "Note: this score is a rule-based indicator, not a probability of fraud.");

        RuleResult r2 = new RuleResult(
                RuleCode.HIGH_FREQUENCY, true, "Too many txns.",
                RuleMetadata.customerSummary(RuleCode.HIGH_FREQUENCY), Map.of());
        String capped = builder.build(
                new RiskScoringEngine.ScoreResult(110, 100, List.of(
                        new RiskScoringEngine.RuleContribution(r1, 60, 60),
                        new RiskScoringEngine.RuleContribution(r2, 50, 50))),
                RiskClassification.HIGH_RISK,
                ScreeningTransactionStatus.BLOCKED);
        assertThat(capped)
                .contains("Risk score 100/100 (HIGH_RISK); status BLOCKED (raw 110, capped at 100).")
                .contains("Triggered rules: High-value transaction (+60): Amount exceeds limit.; High frequency (+50): Too many txns.")
                .contains("rule-based indicator, not a probability of fraud");
    }
}
