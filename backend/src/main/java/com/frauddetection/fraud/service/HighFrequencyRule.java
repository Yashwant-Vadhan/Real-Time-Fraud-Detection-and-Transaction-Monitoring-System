package com.frauddetection.fraud.service;

import com.frauddetection.fraud.domain.CandidateTransaction;
import com.frauddetection.fraud.domain.FraudRule;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleMetadata;
import com.frauddetection.fraud.domain.RuleParams;
import com.frauddetection.fraud.domain.RuleResult;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Evaluates HIGH_FREQUENCY rule per DESIGN §6.6.
 */
@Component
public class HighFrequencyRule implements FraudRule {

    @Override
    public RuleCode code() {
        return RuleCode.HIGH_FREQUENCY;
    }

    @Override
    public RuleResult evaluate(RuleContext ctx) {
        RuleParams.HighFrequencyParams params =
                FraudRuleConfigReader.toHighFrequencyParams(ctx.config().rule(code()));
        CandidateTransaction tx = ctx.tx();
        Instant since = ctx.now().minusSeconds(params.windowSeconds());

        int priorCount = ctx.history().countSince(tx.customerId(), since);
        int observedCount = priorCount + 1;
        boolean triggered = observedCount > params.maxTransactions();

        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("observedCount", observedCount);
        evidence.put("maxTransactions", params.maxTransactions());
        evidence.put("windowSeconds", params.windowSeconds());

        String reason = triggered
                ? observedCount + " transactions within " + params.windowSeconds()
                        + "s exceeds the maximum of " + params.maxTransactions() + "."
                : null;

        return new RuleResult(
                code(),
                triggered,
                reason,
                RuleMetadata.customerSummary(code()),
                evidence);
    }
}
