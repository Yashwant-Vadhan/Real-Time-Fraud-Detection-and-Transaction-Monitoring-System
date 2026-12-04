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
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Evaluates UNUSUAL_LOCATION rule per DESIGN §6.5.
 */
@Component
public class UnusualLocationRule implements FraudRule {

    @Override
    public RuleCode code() {
        return RuleCode.UNUSUAL_LOCATION;
    }

    @Override
    public RuleResult evaluate(RuleContext ctx) {
        RuleParams.UnusualLocationParams params =
                FraudRuleConfigReader.toUnusualLocationParams(ctx.config().rule(code()));
        CandidateTransaction tx = ctx.tx();
        Instant since = ctx.now().minus(params.lookbackDays(), ChronoUnit.DAYS);

        Set<String> known = new LinkedHashSet<>();
        known.add(ctx.customer().registeredLocationNormalized());
        known.addAll(ctx.history().approvedLocations(tx.customerId(), since));

        boolean triggered = !known.contains(tx.locationNormalized());

        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("location", tx.location());
        evidence.put("locationNormalized", tx.locationNormalized());
        evidence.put("knownLocations", List.copyOf(known));
        evidence.put("lookbackDays", params.lookbackDays());

        String reason = triggered
                ? "Transaction location '" + tx.location()
                        + "' is not in the customer's registered or recently approved locations."
                : null;

        return new RuleResult(
                code(),
                triggered,
                reason,
                RuleMetadata.customerSummary(code()),
                evidence);
    }
}
