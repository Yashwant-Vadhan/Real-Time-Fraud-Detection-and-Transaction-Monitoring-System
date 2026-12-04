package com.frauddetection.fraud.domain;

import java.util.Map;

/**
 * Canonical rule display names and customer-facing summaries (DESIGN §6.7).
 */
public final class RuleMetadata {

    private static final Map<RuleCode, String> RULE_NAMES = Map.of(
            RuleCode.HIGH_VALUE, "High-value transaction",
            RuleCode.REPEATED_TXN, "Repeated transaction",
            RuleCode.UNUSUAL_SPENDING, "Unusual spending",
            RuleCode.UNUSUAL_LOCATION, "Unusual location",
            RuleCode.HIGH_FREQUENCY, "High frequency"
    );

    private static final Map<RuleCode, String> CUSTOMER_SUMMARIES = Map.of(
            RuleCode.HIGH_VALUE, "This amount is unusually high.",
            RuleCode.REPEATED_TXN, "Similar payments to the same merchant were made repeatedly in a short time.",
            RuleCode.UNUSUAL_SPENDING, "This amount is much higher than your usual spending.",
            RuleCode.UNUSUAL_LOCATION, "This payment came from a location you haven't used before.",
            RuleCode.HIGH_FREQUENCY, "You made many payments in a short time."
    );

    private RuleMetadata() {
    }

    public static String ruleName(RuleCode code) {
        return RULE_NAMES.get(code);
    }

    public static String customerSummary(RuleCode code) {
        return CUSTOMER_SUMMARIES.get(code);
    }
}
