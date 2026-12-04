package com.frauddetection.fraud.service;

import com.frauddetection.fraud.domain.CandidateTransaction;
import com.frauddetection.fraud.domain.FraudRule;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleMetadata;
import com.frauddetection.fraud.domain.RuleParams;
import com.frauddetection.fraud.domain.RuleResult;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluates UNUSUAL_SPENDING rule per DESIGN §6.4.
 */
@Component
public class UnusualSpendingRule implements FraudRule {

    private static final BigDecimal TWO = new BigDecimal("2");

    @Override
    public RuleCode code() {
        return RuleCode.UNUSUAL_SPENDING;
    }

    @Override
    public RuleResult evaluate(RuleContext ctx) {
        RuleParams.UnusualSpendingParams params =
                FraudRuleConfigReader.toUnusualSpendingParams(ctx.config().rule(code()));
        CandidateTransaction tx = ctx.tx();
        Instant since = ctx.now().minus(params.baselineWindowDays(), ChronoUnit.DAYS);

        List<BigDecimal> amounts = ctx.history().approvedAmounts(
                tx.customerId(), since, params.baselineMaxSamples());

        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("amount", tx.amount().toPlainString());
        evidence.put("historyCount", amounts.size());

        boolean triggered;
        String reason = null;
        if (amounts.size() >= params.minHistoryCount()) {
            BigDecimal median = computeMedian(amounts);
            BigDecimal threshold = median.multiply(params.deviationMultiplier());
            triggered = tx.amount().compareTo(threshold) > 0;
            evidence.put("basis", "MEDIAN");
            evidence.put("baselineMedian", median.toPlainString());
            evidence.put("deviationMultiplier", params.deviationMultiplier().toPlainString());
            if (triggered) {
                reason = "Amount " + HighValueRule.formatInr(tx.amount()) + " exceeds "
                        + params.deviationMultiplier().stripTrailingZeros().toPlainString()
                        + "× the baseline median " + HighValueRule.formatInr(median) + ".";
            }
        } else {
            triggered = tx.amount().compareTo(params.fallbackThreshold()) > 0;
            evidence.put("basis", "FALLBACK");
            evidence.put("fallbackThreshold", params.fallbackThreshold().toPlainString());
            if (triggered) {
                reason = "Amount " + HighValueRule.formatInr(tx.amount())
                        + " exceeds the fallback spending threshold "
                        + HighValueRule.formatInr(params.fallbackThreshold()) + ".";
            }
        }

        return new RuleResult(
                code(),
                triggered,
                reason,
                RuleMetadata.customerSummary(code()),
                evidence);
    }

    static BigDecimal computeMedian(List<BigDecimal> values) {
        List<BigDecimal> sorted = new ArrayList<>(values);
        sorted.sort(Comparator.naturalOrder());
        int size = sorted.size();
        if (size % 2 == 1) {
            return sorted.get(size / 2).setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal low = sorted.get((size / 2) - 1);
        BigDecimal high = sorted.get(size / 2);
        return low.add(high).divide(TWO, 2, RoundingMode.HALF_UP);
    }
}
