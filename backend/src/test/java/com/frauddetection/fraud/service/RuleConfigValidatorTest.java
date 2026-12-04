package com.frauddetection.fraud.service;

import com.frauddetection.common.exception.ApiError;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.fraud.domain.RuleCode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RuleConfigValidatorTest {

    private final RuleConfigValidator validator = new RuleConfigValidator();

    @Test
    void acceptsValidBoundaryParametersForAllFiveRulesAndThresholds() {
        assertThatCode(() -> validator.validateRuleUpdate(RuleCode.HIGH_VALUE, true, 0, Map.of(
                "absoluteLimit", new BigDecimal("1.00"),
                "customerMaxFactor", new BigDecimal("1.0"),
                "minHistoryCount", 1,
                "historyWindowDays", 365))).doesNotThrowAnyException();

        assertThatCode(() -> validator.validateRuleUpdate(RuleCode.REPEATED_TXN, false, 100, Map.of(
                "repeatCount", 2,
                "windowSeconds", 86400,
                "amountTolerancePercent", new BigDecimal("50.0")))).doesNotThrowAnyException();

        assertThatCode(() -> validator.validateRuleUpdate(RuleCode.UNUSUAL_SPENDING, true, 20, Map.of(
                "deviationMultiplier", new BigDecimal("100.0"),
                "minHistoryCount", 10,
                "baselineWindowDays", 1,
                "baselineMaxSamples", 10,
                "fallbackThreshold", new BigDecimal("10000000.00")))).doesNotThrowAnyException();

        assertThatCode(() -> validator.validateRuleUpdate(RuleCode.UNUSUAL_LOCATION, true, 15, Map.of(
                "lookbackDays", 730))).doesNotThrowAnyException();

        assertThatCode(() -> validator.validateRuleUpdate(RuleCode.HIGH_FREQUENCY, true, 10, Map.of(
                "maxTransactions", 100,
                "windowSeconds", 10))).doesNotThrowAnyException();

        assertThatCode(() -> validator.validateThresholds(1, 100)).doesNotThrowAnyException();
    }

    @Test
    void rejectsUnknownKeysOutOfRangeAndCrossFieldViolations() {
        assertThatThrownBy(() -> validator.validateRuleUpdate(RuleCode.UNUSUAL_LOCATION, true, 15, Map.of(
                "lookbackDays", 731,
                "extraKey", 123)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(apiEx.getErrors())
                            .extracting(ApiError.FieldErrorDetail::field)
                            .contains("params.lookbackDays", "params.extraKey");
                });

        assertThatThrownBy(() -> validator.validateRuleUpdate(RuleCode.UNUSUAL_SPENDING, true, 101, Map.of(
                "deviationMultiplier", new BigDecimal("0.9"),
                "minHistoryCount", 20,
                "baselineWindowDays", 90,
                "baselineMaxSamples", 10,
                "fallbackThreshold", new BigDecimal("0.50"))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrors())
                            .extracting(ApiError.FieldErrorDetail::field)
                            .contains("weight", "params.deviationMultiplier", "params.baselineMaxSamples", "params.fallbackThreshold");
                });

        assertThatThrownBy(() -> validator.validateThresholds(60, 60))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }
}
