package com.frauddetection.fraud.service;

import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.FraudRule;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleResult;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Evaluates all enabled {@link FraudRule} beans in fixed {@link RuleCode} order (DESIGN §6.1).
 */
@Service
public class FraudRuleEngine {

    private final Map<RuleCode, FraudRule> rulesByCode;

    public FraudRuleEngine(List<FraudRule> rules) {
        Objects.requireNonNull(rules, "rules must not be null");
        Map<RuleCode, FraudRule> map = new EnumMap<>(RuleCode.class);
        for (FraudRule rule : rules) {
            map.put(rule.code(), rule);
        }
        this.rulesByCode = Map.copyOf(map);
    }

    /**
     * Evaluates enabled fraud rules in fixed {@link RuleCode} order and returns their results.
     */
    public List<RuleResult> evaluate(RuleContext ctx) {
        Objects.requireNonNull(ctx, "ctx must not be null");
        List<RuleResult> results = new ArrayList<>();
        for (RuleCode code : RuleCode.values()) {
            ConfigSnapshot.RuleConfigEntry entry = ctx.config().rule(code);
            if (!entry.enabled()) {
                continue;
            }
            FraudRule rule = rulesByCode.get(code);
            if (rule != null) {
                results.add(rule.evaluate(ctx));
            }
        }
        return List.copyOf(results);
    }
}
