package com.frauddetection.fraud.service;

import com.frauddetection.fraud.domain.CandidateTransaction;
import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.FraudRule;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleMetadata;
import com.frauddetection.fraud.domain.RuleParams;
import com.frauddetection.fraud.domain.RuleResult;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Evaluates HIGH_VALUE rule per DESIGN §6.2.
 */
@Component
public class HighValueRule implements FraudRule {

    @Override
    public RuleCode code() {
        return RuleCode.HIGH_VALUE;
    }

    @Override
    public RuleResult evaluate(RuleContext ctx) {
        RuleParams.HighValueParams params = FraudRuleConfigReader.toHighValueParams(ctx.config().rule(code()));
        CandidateTransaction tx = ctx.tx();
        BigDecimal amount = tx.amount();

        boolean absTriggered = amount.compareTo(params.absoluteLimit()) > 0;

        Instant since = ctx.now().minus(params.historyWindowDays(), ChronoUnit.DAYS);
        int historyCount = ctx.history().countApproved(tx.customerId(), since);
        Optional<BigDecimal> maxApproved = ctx.history().maxApprovedAmount(tx.customerId(), since);

        boolean custTriggered = historyCount >= params.minHistoryCount()
                && maxApproved.isPresent()
                && amount.compareTo(params.customerMaxFactor().multiply(maxApproved.get())) > 0;

        boolean triggered = absTriggered || custTriggered;

        List<String> basis = new ArrayList<>();
        if (absTriggered) {
            basis.add("ABSOLUTE_LIMIT");
        }
        if (custTriggered) {
            basis.add("CUSTOMER_HISTORY");
        }

        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("amount", amount.toPlainString());
        evidence.put("absoluteLimit", params.absoluteLimit().toPlainString());
        evidence.put("basis", List.copyOf(basis));
        maxApproved.ifPresent(max -> evidence.put("customerMax", max.toPlainString()));
        evidence.put("historyCount", historyCount);

        String reason = buildReason(amount, params, absTriggered, custTriggered, maxApproved.orElse(null));
        return new RuleResult(
                code(),
                triggered,
                reason,
                RuleMetadata.customerSummary(code()),
                evidence);
    }

    private static String buildReason(
            BigDecimal amount,
            RuleParams.HighValueParams params,
            boolean absTriggered,
            boolean custTriggered,
            BigDecimal customerMax) {
        if (!absTriggered && !custTriggered) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        if (absTriggered) {
            parts.add("Amount " + formatInr(amount) + " exceeds the absolute limit " + formatInr(params.absoluteLimit()) + ".");
        }
        if (custTriggered && customerMax != null) {
            parts.add("Amount " + formatInr(amount) + " exceeds "
                    + params.customerMaxFactor().stripTrailingZeros().toPlainString()
                    + "× the customer's largest approved amount " + formatInr(customerMax) + ".");
        }
        return String.join(" ", parts);
    }

    static String formatInr(BigDecimal value) {
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return "₹" + df.format(value);
    }
}
