package com.frauddetection.fraud.service;

import com.frauddetection.common.exception.ApiError;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.fraud.domain.RuleCode;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates fraud rule configuration updates and classification thresholds against DESIGN §6.8 ranges.
 */
@Component
public class RuleConfigValidator {

    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal TEN_MILLION = new BigDecimal("10000000.00");
    private static final BigDecimal FIFTY = new BigDecimal("50.0");
    private static final BigDecimal HUNDRED = new BigDecimal("100.0");

    private static final Map<RuleCode, Set<String>> ALLOWED_KEYS = Map.of(
            RuleCode.HIGH_VALUE, Set.of("absoluteLimit", "customerMaxFactor", "minHistoryCount", "historyWindowDays"),
            RuleCode.REPEATED_TXN, Set.of("repeatCount", "windowSeconds", "amountTolerancePercent"),
            RuleCode.UNUSUAL_SPENDING, Set.of(
                    "deviationMultiplier", "minHistoryCount", "baselineWindowDays",
                    "baselineMaxSamples", "fallbackThreshold"),
            RuleCode.UNUSUAL_LOCATION, Set.of("lookbackDays"),
            RuleCode.HIGH_FREQUENCY, Set.of("maxTransactions", "windowSeconds")
    );

    /**
     * Validates a rule update payload, throwing {@link ApiException} ({@code VALIDATION_ERROR}) on any violation.
     */
    public void validateRuleUpdate(
            RuleCode ruleCode,
            Boolean enabled,
            Integer weight,
            Map<String, Object> params) {
        List<ApiError.FieldErrorDetail> errors = new ArrayList<>();
        if (enabled == null) {
            errors.add(new ApiError.FieldErrorDetail("enabled", "enabled is required"));
        }
        if (weight == null || weight < 0 || weight > 100) {
            errors.add(new ApiError.FieldErrorDetail("weight", "weight must be between 0 and 100"));
        }
        if (params == null) {
            errors.add(new ApiError.FieldErrorDetail("params", "params is required"));
        } else {
            validateParams(ruleCode, params, errors);
        }

        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid rule configuration.", errors);
        }
    }

    /**
     * Validates classification thresholds ({@code 1 <= suspiciousMin < highRiskMin <= 100}).
     */
    public void validateThresholds(Integer suspiciousMin, Integer highRiskMin) {
        List<ApiError.FieldErrorDetail> errors = new ArrayList<>();
        if (suspiciousMin == null || suspiciousMin < 1 || suspiciousMin > 100) {
            errors.add(new ApiError.FieldErrorDetail("suspiciousMin", "suspiciousMin must be between 1 and 100"));
        }
        if (highRiskMin == null || highRiskMin < 1 || highRiskMin > 100) {
            errors.add(new ApiError.FieldErrorDetail("highRiskMin", "highRiskMin must be between 1 and 100"));
        }
        if (suspiciousMin != null && highRiskMin != null && suspiciousMin >= highRiskMin) {
            errors.add(new ApiError.FieldErrorDetail(
                    "suspiciousMin", "suspiciousMin must be strictly less than highRiskMin"));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid classification thresholds.", errors);
        }
    }

    private void validateParams(RuleCode ruleCode, Map<String, Object> params, List<ApiError.FieldErrorDetail> errors) {
        Set<String> allowed = ALLOWED_KEYS.get(ruleCode);
        for (String key : params.keySet()) {
            if (!allowed.contains(key)) {
                errors.add(new ApiError.FieldErrorDetail("params." + key, "Unknown parameter '" + key + "'"));
            }
        }
        switch (ruleCode) {
            case HIGH_VALUE -> validateHighValue(params, errors);
            case REPEATED_TXN -> validateRepeatedTxn(params, errors);
            case UNUSUAL_SPENDING -> validateUnusualSpending(params, errors);
            case UNUSUAL_LOCATION -> requireInt(params, "lookbackDays", 1, 730, errors);
            case HIGH_FREQUENCY -> {
                requireInt(params, "maxTransactions", 1, 100, errors);
                requireInt(params, "windowSeconds", 10, 86_400, errors);
            }
        }
    }

    private void validateHighValue(Map<String, Object> params, List<ApiError.FieldErrorDetail> errors) {
        requireDecimal(params, "absoluteLimit", ONE, TEN_MILLION, errors);
        requireDecimal(params, "customerMaxFactor", ONE, HUNDRED, errors);
        requireInt(params, "minHistoryCount", 1, 100, errors);
        requireInt(params, "historyWindowDays", 1, 365, errors);
    }

    private void validateRepeatedTxn(Map<String, Object> params, List<ApiError.FieldErrorDetail> errors) {
        requireInt(params, "repeatCount", 2, 20, errors);
        requireInt(params, "windowSeconds", 10, 86_400, errors);
        requireDecimal(params, "amountTolerancePercent", ZERO, FIFTY, errors);
    }

    private void validateUnusualSpending(Map<String, Object> params, List<ApiError.FieldErrorDetail> errors) {
        requireDecimal(params, "deviationMultiplier", ONE, HUNDRED, errors);
        Integer minHistory = requireInt(params, "minHistoryCount", 1, 100, errors);
        requireInt(params, "baselineWindowDays", 1, 365, errors);
        Integer maxSamples = requireInt(params, "baselineMaxSamples", 5, 1_000, errors);
        if (minHistory != null && maxSamples != null && maxSamples < minHistory) {
            errors.add(new ApiError.FieldErrorDetail(
                    "params.baselineMaxSamples", "baselineMaxSamples must be >= minHistoryCount"));
        }
        requireDecimal(params, "fallbackThreshold", ONE, TEN_MILLION, errors);
    }

    private Integer requireInt(
            Map<String, Object> params,
            String key,
            int min,
            int max,
            List<ApiError.FieldErrorDetail> errors) {
        Object raw = params.get(key);
        if (raw == null) {
            errors.add(new ApiError.FieldErrorDetail("params." + key, key + " is required"));
            return null;
        }
        if (raw instanceof Boolean) {
            errors.add(new ApiError.FieldErrorDetail("params." + key, key + " must be an integer"));
            return null;
        }
        try {
            BigDecimal bd = new BigDecimal(String.valueOf(raw).trim());
            int val = bd.intValueExact();
            if (val < min || val > max) {
                errors.add(new ApiError.FieldErrorDetail(
                        "params." + key, key + " must be between " + min + " and " + max));
                return null;
            }
            return val;
        } catch (NumberFormatException | ArithmeticException ex) {
            errors.add(new ApiError.FieldErrorDetail("params." + key, key + " must be an integer"));
            return null;
        }
    }

    private void requireDecimal(
            Map<String, Object> params,
            String key,
            BigDecimal min,
            BigDecimal max,
            List<ApiError.FieldErrorDetail> errors) {
        Object raw = params.get(key);
        if (raw == null) {
            errors.add(new ApiError.FieldErrorDetail("params." + key, key + " is required"));
            return;
        }
        if (raw instanceof Boolean) {
            errors.add(new ApiError.FieldErrorDetail("params." + key, key + " must be a number"));
            return;
        }
        try {
            BigDecimal bd = new BigDecimal(String.valueOf(raw).trim());
            if (bd.compareTo(min) < 0 || bd.compareTo(max) > 0) {
                errors.add(new ApiError.FieldErrorDetail(
                        "params." + key, key + " must be between " + min + " and " + max));
            }
        } catch (NumberFormatException ex) {
            errors.add(new ApiError.FieldErrorDetail("params." + key, key + " must be a number"));
        }
    }
}
