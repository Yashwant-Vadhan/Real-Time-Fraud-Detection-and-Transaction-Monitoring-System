package com.frauddetection.risk.service;

import com.frauddetection.fraud.domain.RuleMetadata;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.ScreeningTransactionStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Builds deterministic risk assessment explanations matching DESIGN §6.7.
 */
@Component
public class ExplanationBuilder {

    public static final String INDICATOR_NOTE =
            "Note: this score is a rule-based indicator, not a probability of fraud.";

    /**
     * Builds the deterministic explanation string for zero, one, or many triggered rules.
     */
    public String build(
            RiskScoringEngine.ScoreResult scoreResult,
            RiskClassification classification,
            ScreeningTransactionStatus status) {
        StringBuilder sb = new StringBuilder();
        sb.append("Risk score ")
                .append(scoreResult.riskScore())
                .append("/100 (")
                .append(classification.name())
                .append("); status ")
                .append(status.name());

        if (scoreResult.rawScore() > 100) {
            sb.append(" (raw ").append(scoreResult.rawScore()).append(", capped at 100)");
        }
        sb.append(". ");

        List<RiskScoringEngine.RuleContribution> contributions = scoreResult.contributions();
        if (contributions.isEmpty()) {
            sb.append("No rules triggered.");
        } else {
            String details = contributions.stream()
                    .map(c -> RuleMetadata.ruleName(c.result().code())
                            + " (+" + c.contribution() + "): "
                            + c.result().reason())
                    .collect(Collectors.joining("; "));
            sb.append("Triggered rules: ").append(details);
        }

        sb.append(" | ").append(INDICATOR_NOTE);
        return sb.toString();
    }
}
