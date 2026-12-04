package com.frauddetection.fraud.service;

import com.frauddetection.fraud.domain.CandidateTransaction;
import com.frauddetection.fraud.domain.FraudRule;
import com.frauddetection.fraud.domain.HistoryEntry;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleMetadata;
import com.frauddetection.fraud.domain.RuleParams;
import com.frauddetection.fraud.domain.RuleResult;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluates REPEATED_TXN rule per DESIGN §6.3.
 */
@Component
public class RepeatedTxnRule implements FraudRule {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    @Override
    public RuleCode code() {
        return RuleCode.REPEATED_TXN;
    }

    @Override
    public RuleResult evaluate(RuleContext ctx) {
        RuleParams.RepeatedTxnParams params = FraudRuleConfigReader.toRepeatedTxnParams(ctx.config().rule(code()));
        CandidateTransaction tx = ctx.tx();
        Instant since = ctx.now().minusSeconds(params.windowSeconds());

        List<HistoryEntry> entries = ctx.history().entriesSince(tx.customerId(), since);
        BigDecimal maxDiff = tx.amount()
                .multiply(params.amountTolerancePercent())
                .divide(HUNDRED, 6, RoundingMode.HALF_UP);

        int matchingHistory = 0;
        for (HistoryEntry entry : entries) {
            if (!entry.timestamp().isBefore(since)
                    && entry.merchantNormalized().equals(tx.merchantNormalized())
                    && entry.amount().subtract(tx.amount()).abs().compareTo(maxDiff) <= 0) {
                matchingHistory++;
            }
        }

        int totalCount = matchingHistory + 1;
        boolean triggered = totalCount >= params.repeatCount();

        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("count", totalCount);
        evidence.put("repeatCount", params.repeatCount());
        evidence.put("windowSeconds", params.windowSeconds());
        evidence.put("amountTolerancePercent", params.amountTolerancePercent().toPlainString());
        evidence.put("merchantNormalized", tx.merchantNormalized());

        String reason = triggered
                ? totalCount + " similar transactions to '" + tx.merchantName()
                        + "' within " + params.windowSeconds() + "s (threshold " + params.repeatCount() + ")."
                : null;

        return new RuleResult(
                code(),
                triggered,
                reason,
                RuleMetadata.customerSummary(code()),
                evidence);
    }
}
