package com.frauddetection.risk.service;

import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.RuleResult;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Computes raw and capped (0..100) weighted risk scores from evaluated fraud rules (DESIGN §6.7).
 */
@Component
public class RiskScoringEngine {

    /**
     * Scores triggered, enabled rules against {@code config}, capping the final {@code riskScore} at 100.
     */
    public ScoreResult score(List<RuleResult> results, ConfigSnapshot config) {
        Objects.requireNonNull(results, "results must not be null");
        Objects.requireNonNull(config, "config must not be null");

        int rawScore = 0;
        List<RuleContribution> contributions = new ArrayList<>();
        for (RuleResult result : results) {
            if (!result.triggered()) {
                continue;
            }
            ConfigSnapshot.RuleConfigEntry ruleConfig = config.rule(result.code());
            if (!ruleConfig.enabled()) {
                continue;
            }
            int weight = ruleConfig.weight();
            rawScore += weight;
            contributions.add(new RuleContribution(result, weight, weight));
        }
        int riskScore = Math.min(100, rawScore);
        return new ScoreResult(rawScore, riskScore, List.copyOf(contributions));
    }

    public record ScoreResult(
            int rawScore,
            int riskScore,
            List<RuleContribution> contributions
    ) {
        public ScoreResult {
            contributions = contributions == null ? List.of() : List.copyOf(contributions);
        }
    }

    public record RuleContribution(
            RuleResult result,
            int weight,
            int contribution
    ) {
    }
}
