package com.frauddetection.fraud.service;

import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.FraudRuleConfiguration;
import com.frauddetection.fraud.domain.RiskClassificationConfig;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleParams;
import com.frauddetection.fraud.repository.FraudRuleConfigurationRepository;
import com.frauddetection.fraud.repository.RiskClassificationConfigRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

/**
 * Loads an immutable {@link ConfigSnapshot} of all fraud rule configurations and classification thresholds.
 */
@Service
public class FraudRuleConfigReader {

    private final FraudRuleConfigurationRepository ruleRepository;
    private final RiskClassificationConfigRepository classificationRepository;

    public FraudRuleConfigReader(
            FraudRuleConfigurationRepository ruleRepository,
            RiskClassificationConfigRepository classificationRepository) {
        this.ruleRepository = ruleRepository;
        this.classificationRepository = classificationRepository;
    }

    /**
     * Reads the current rule configurations and classification thresholds as an immutable snapshot.
     */
    @Transactional(readOnly = true)
    public ConfigSnapshot readSnapshot() {
        Map<RuleCode, ConfigSnapshot.RuleConfigEntry> rules = new EnumMap<>(RuleCode.class);
        for (FraudRuleConfiguration config : ruleRepository.findAll()) {
            rules.put(
                    config.getRuleCode(),
                    new ConfigSnapshot.RuleConfigEntry(
                            config.getRuleCode(),
                            config.isEnabled(),
                            config.getWeight(),
                            config.getParams()));
        }
        RiskClassificationConfig thresholds = classificationRepository
                .findById(RiskClassificationConfig.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("Missing risk_classification_config row id=1"));

        return new ConfigSnapshot(rules, thresholds.getSuspiciousMin(), thresholds.getHighRiskMin());
    }

    public static RuleParams.HighValueParams toHighValueParams(ConfigSnapshot.RuleConfigEntry entry) {
        Map<String, Object> p = entry.params();
        return new RuleParams.HighValueParams(
                decimal(p.get("absoluteLimit")),
                decimal(p.get("customerMaxFactor")),
                integer(p.get("minHistoryCount")),
                integer(p.get("historyWindowDays")));
    }

    public static RuleParams.RepeatedTxnParams toRepeatedTxnParams(ConfigSnapshot.RuleConfigEntry entry) {
        Map<String, Object> p = entry.params();
        return new RuleParams.RepeatedTxnParams(
                integer(p.get("repeatCount")),
                integer(p.get("windowSeconds")),
                decimal(p.get("amountTolerancePercent")));
    }

    public static RuleParams.UnusualSpendingParams toUnusualSpendingParams(ConfigSnapshot.RuleConfigEntry entry) {
        Map<String, Object> p = entry.params();
        return new RuleParams.UnusualSpendingParams(
                decimal(p.get("deviationMultiplier")),
                integer(p.get("minHistoryCount")),
                integer(p.get("baselineWindowDays")),
                integer(p.get("baselineMaxSamples")),
                decimal(p.get("fallbackThreshold")));
    }

    public static RuleParams.UnusualLocationParams toUnusualLocationParams(ConfigSnapshot.RuleConfigEntry entry) {
        Map<String, Object> p = entry.params();
        return new RuleParams.UnusualLocationParams(integer(p.get("lookbackDays")));
    }

    public static RuleParams.HighFrequencyParams toHighFrequencyParams(ConfigSnapshot.RuleConfigEntry entry) {
        Map<String, Object> p = entry.params();
        return new RuleParams.HighFrequencyParams(
                integer(p.get("maxTransactions")),
                integer(p.get("windowSeconds")));
    }

    private static BigDecimal decimal(Object value) {
        if (value instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(String.valueOf(value));
    }

    private static int integer(Object value) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }
}
