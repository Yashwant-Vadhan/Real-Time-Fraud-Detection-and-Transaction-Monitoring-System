package com.frauddetection.simulation.dto;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.fraud.domain.RuleCode;

import java.util.List;
import java.util.Locale;

/**
 * Canonical built-in fraud demonstration scenarios defined in DESIGN §7.5.
 */
public enum FraudScenarioCode {

    HIGH_VALUE(
            "High-value payment",
            "Submits a single transaction exceeding the configured absolute high-value limit from a familiar location.",
            List.of(RuleCode.HIGH_VALUE)),

    REPEATED(
            "Repeated payments",
            "Submits back-to-back similar transactions to the same merchant within the repeat window.",
            List.of(RuleCode.REPEATED_TXN)),

    UNUSUAL_SPENDING(
            "Spending spike",
            "Seeds baseline history if needed, then submits a payment well above the customer's median spending.",
            List.of(RuleCode.UNUSUAL_SPENDING)),

    UNUSUAL_LOCATION(
            "New location",
            "Submits a normal-value transaction from a location not in the customer's known history.",
            List.of(RuleCode.UNUSUAL_LOCATION)),

    HIGH_FREQUENCY(
            "Burst of payments",
            "Submits a rapid burst of distinct transactions exceeding the configured frequency window limit.",
            List.of(RuleCode.HIGH_FREQUENCY)),

    COMBO_VALUE_LOCATION(
            "High value + new location",
            "Combines a high-value amount with an unfamiliar location to trigger high-risk blocking.",
            List.of(RuleCode.HIGH_VALUE, RuleCode.UNUSUAL_LOCATION)),

    COMBO_REPEAT_FREQUENCY(
            "Repeated burst",
            "Submits identical repeated transactions at high frequency to trigger both repetition and velocity rules.",
            List.of(RuleCode.REPEATED_TXN, RuleCode.HIGH_FREQUENCY)),

    COMBO_ALL(
            "Everything at once",
            "Submits a rapid burst of identical high-value transactions from an unknown location to trigger all five rules.",
            List.of(
                    RuleCode.HIGH_VALUE,
                    RuleCode.REPEATED_TXN,
                    RuleCode.UNUSUAL_SPENDING,
                    RuleCode.UNUSUAL_LOCATION,
                    RuleCode.HIGH_FREQUENCY));

    private final String displayName;
    private final String description;
    private final List<RuleCode> expectedRules;

    FraudScenarioCode(String displayName, String description, List<RuleCode> expectedRules) {
        this.displayName = displayName;
        this.description = description;
        this.expectedRules = List.copyOf(expectedRules);
    }

    public String displayName() {
        return displayName;
    }

    public String description() {
        return description;
    }

    public List<RuleCode> expectedRules() {
        return expectedRules;
    }

    public List<String> expectedRuleNames() {
        return expectedRules.stream().map(RuleCode::name).toList();
    }

    public FraudScenarioDescriptor toDescriptor() {
        return new FraudScenarioDescriptor(name(), displayName, description, expectedRuleNames());
    }

    public static FraudScenarioCode fromCode(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Fraud scenario not found.");
        }
        try {
            return FraudScenarioCode.valueOf(rawCode.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Unknown fraud scenario: " + rawCode);
        }
    }
}
