package com.frauddetection.fraud.domain;

/**
 * Fraud detection rule SPI evaluated by {@code FraudRuleEngine} (DESIGN §6.1).
 */
public interface FraudRule {

    RuleCode code();

    RuleResult evaluate(RuleContext ctx);
}
