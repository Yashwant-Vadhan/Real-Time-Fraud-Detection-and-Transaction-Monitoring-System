package com.frauddetection.fraud;

import com.frauddetection.common.util.TextNormalizer;
import com.frauddetection.fraud.domain.CandidateTransaction;
import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.CustomerSnapshot;
import com.frauddetection.fraud.domain.FraudRuleConfiguration;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleResult;
import com.frauddetection.fraud.domain.TransactionHistoryPort;
import com.frauddetection.fraud.repository.FraudRuleConfigurationRepository;
import com.frauddetection.fraud.service.FraudRuleConfigReader;
import com.frauddetection.fraud.service.FraudRuleEngine;
import com.frauddetection.risk.service.RiskScoringEngine;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Real PostgreSQL integration tests running {@link FraudRuleEngine} through
 * {@link TransactionHistoryPort} ({@code JpaTransactionHistoryAdapter}) for millisecond window
 * boundaries, approved-only vs all-status counting, normalization, and disabled rules (T3-017).
 */
class RuleBoundaryPostgresIT extends AbstractIntegrationTest {

    @Autowired
    private FraudRuleEngine fraudRuleEngine;

    @Autowired
    private FraudRuleConfigReader configReader;

    @Autowired
    private TransactionHistoryPort historyPort;

    @Autowired
    private RiskScoringEngine riskScoringEngine;

    @Autowired
    private FraudRuleConfigurationRepository ruleConfigRepository;

    @Test
    void windowBoundariesAreInclusiveAtExactWindowSecondsAndExcludeOneMillisecondOlder() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .registeredLocation("Chennai")
                .build());
        Instant now = clock.instant();

        // Repeated window = 300s: 1 txn at exact boundary (now - 300s) + 1 at now - 10s + current = 3 -> triggers
        testData.insertTransaction(testData.transaction(customer.customerId())
                .amount("499.00").merchantName("Coffee Corner").timestamp(now.minusSeconds(300)).build());
        testData.insertTransaction(testData.transaction(customer.customerId())
                .amount("499.00").merchantName("Coffee Corner").timestamp(now.minusSeconds(10)).build());

        Map<RuleCode, RuleResult> atExactBoundary = evaluateAll(customer, "499.00", "Coffee Corner", "Chennai", now);
        assertThat(atExactBoundary.get(RuleCode.REPEATED_TXN).triggered()).isTrue();

        // Advance evaluation time by 1 ms: the now - 300s row is now 300.001s old -> excluded -> count 2 < 3
        Map<RuleCode, RuleResult> oneMsLater = evaluateAll(
                customer, "499.00", "Coffee Corner", "Chennai", now.plusMillis(1));
        assertThat(oneMsLater.get(RuleCode.REPEATED_TXN).triggered()).isFalse();

        // High frequency window = 600s: add 3 more rows at now - 600s (total 5 prior + current = 6 > 5 -> triggers)
        for (int i = 0; i < 3; i++) {
            testData.insertTransaction(testData.transaction(customer.customerId())
                    .amount("150.00").merchantName("Shop " + i).timestamp(now.minusSeconds(600)).build());
        }
        Map<RuleCode, RuleResult> freqAtExact = evaluateAll(customer, "120.00", "Other Shop", "Chennai", now);
        assertThat(freqAtExact.get(RuleCode.HIGH_FREQUENCY).triggered()).isTrue();

        // 1 ms later: the 3 rows at now - 600s fall out of the window -> only 2 prior + current = 3 <= 5
        Map<RuleCode, RuleResult> freqOneMsLater = evaluateAll(
                customer, "120.00", "Other Shop", "Chennai", now.plusMillis(1));
        assertThat(freqOneMsLater.get(RuleCode.HIGH_FREQUENCY).triggered()).isFalse();
    }

    @Test
    void baselinesExcludeBlockedAndFlaggedWhileRepeatedAndFrequencyCountAllStatuses() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .registeredLocation("Chennai")
                .build());
        Instant now = clock.instant();

        // Insert 5 BLOCKED/FLAGGED high-value transactions in Dubai to merchant "Jewel Palace"
        for (int i = 0; i < 5; i++) {
            testData.insertTransaction(testData.transaction(customer.customerId())
                    .amount("40000.00")
                    .merchantName("Jewel Palace")
                    .location("Dubai")
                    .status(i % 2 == 0 ? "BLOCKED" : "FLAGGED")
                    .riskScore(70)
                    .riskClassification("HIGH_RISK")
                    .timestamp(now.minusSeconds(60L + i))
                    .build());
        }

        // Candidate: amount 20000.01 in Dubai to Jewel Palace:
        // - UNUSUAL_SPENDING: 0 APPROVED history -> uses fallback 20000.00 -> 20000.01 triggers!
        // - UNUSUAL_LOCATION: Dubai only appeared in BLOCKED/FLAGGED -> still unknown -> triggers!
        // - REPEATED_TXN: counts all statuses (5 prior at 40000 != 20000.01, so test matching 40000 below)
        // - HIGH_FREQUENCY: counts all statuses (5 prior + current = 6 > 5) -> triggers!
        Map<RuleCode, RuleResult> results = evaluateAll(customer, "20000.01", "Jewel Palace", "Dubai", now);
        assertThat(results.get(RuleCode.UNUSUAL_SPENDING).triggered()).isTrue();
        assertThat(results.get(RuleCode.UNUSUAL_LOCATION).triggered()).isTrue();
        assertThat(results.get(RuleCode.HIGH_FREQUENCY).triggered()).isTrue();

        // Matching 40000.00 to Jewel Palace triggers REPEATED_TXN from BLOCKED/FLAGGED attempts
        Map<RuleCode, RuleResult> repeatedResults = evaluateAll(customer, "40000.00", "Jewel Palace", "Chennai", now);
        assertThat(repeatedResults.get(RuleCode.REPEATED_TXN).triggered()).isTrue();

        // Now add an APPROVED transaction in Dubai -> Dubai becomes known for UNUSUAL_LOCATION
        testData.insertTransaction(testData.transaction(customer.customerId())
                .amount("300.00")
                .merchantName("Cafe")
                .location("Dubai")
                .status("APPROVED")
                .riskScore(15)
                .riskClassification("NORMAL")
                .timestamp(now.minusSeconds(5))
                .build());
        Map<RuleCode, RuleResult> afterApprovedLoc = evaluateAll(customer, "300.00", "Book Haven", "Dubai", now);
        assertThat(afterApprovedLoc.get(RuleCode.UNUSUAL_LOCATION).triggered()).isFalse();
    }

    @Test
    void normalizationMatchesMerchantAndLocationAcrossCaseAndExtraWhitespaceInPostgres() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .registeredLocation("Chennai")
                .build());
        Instant now = clock.instant();

        testData.insertTransaction(testData.transaction(customer.customerId())
                .amount("250.00")
                .merchantName("  Quick   Bites  Cafe ")
                .location("  New   York ")
                .status("APPROVED")
                .timestamp(now.minusSeconds(120))
                .build());
        testData.insertTransaction(testData.transaction(customer.customerId())
                .amount("250.00")
                .merchantName("QUICK BITES CAFE")
                .location("new york")
                .status("APPROVED")
                .timestamp(now.minusSeconds(60))
                .build());

        Map<RuleCode, RuleResult> results = evaluateAll(customer, "250.00", "quick bites cafe", "NEW   YORK", now);
        assertThat(results.get(RuleCode.REPEATED_TXN).triggered()).isTrue();
        assertThat(results.get(RuleCode.UNUSUAL_LOCATION).triggered()).isFalse();
    }

    @Test
    void disabledRuleInDatabaseConfigIsNotEvaluatedOrScored() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .registeredLocation("Chennai")
                .build());
        jdbcTemplate.update("UPDATE fraud_rule_configurations SET enabled = false WHERE rule_code = 'HIGH_VALUE'");

        ConfigSnapshot snapshot = configReader.readSnapshot();
        RuleContext ctx = buildContext(customer, "90000.00", "Jewel Palace", "Chennai", clock.instant(), snapshot);
        List<RuleResult> results = fraudRuleEngine.evaluate(ctx);

        assertThat(results).extracting(RuleResult::code).doesNotContain(RuleCode.HIGH_VALUE);
        RiskScoringEngine.ScoreResult score = riskScoringEngine.score(results, snapshot);
        // Only UNUSUAL_SPENDING (+20) triggers; HIGH_VALUE (+30) is disabled
        assertThat(score.riskScore()).isEqualTo(20);
    }

    @Test
    void staleVersionUpdateFailsWithOptimisticLockConflict() {
        FraudRuleConfiguration first = ruleConfigRepository.findById(RuleCode.HIGH_VALUE).orElseThrow();
        FraudRuleConfiguration stale = ruleConfigRepository.findById(RuleCode.HIGH_VALUE).orElseThrow();

        first.update(true, (short) 35, first.getParams(), null, clock.instant());
        ruleConfigRepository.saveAndFlush(first);

        stale.update(true, (short) 40, stale.getParams(), null, clock.instant().plusSeconds(1));
        assertThatThrownBy(() -> ruleConfigRepository.saveAndFlush(stale))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void configChangeAffectsOnlyNextEvaluationAndCapturedSnapshotPreservesPriorConfig() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .registeredLocation("Chennai")
                .build());
        Instant now = clock.instant();

        ConfigSnapshot before = configReader.readSnapshot();
        Map<RuleCode, RuleResult> evalBefore = fraudRuleEngine
                .evaluate(buildContext(customer, "60000.00", "Jewel Palace", "Chennai", now, before))
                .stream()
                .collect(Collectors.toMap(RuleResult::code, r -> r));
        assertThat(evalBefore.get(RuleCode.HIGH_VALUE).triggered()).isTrue();
        assertThat(before.rule(RuleCode.HIGH_VALUE).weight()).isEqualTo(30);

        FraudRuleConfiguration entity = ruleConfigRepository.findById(RuleCode.HIGH_VALUE).orElseThrow();
        entity.update(
                true,
                (short) 10,
                Map.of(
                        "absoluteLimit", 100000.00,
                        "customerMaxFactor", 1.5,
                        "minHistoryCount", 5,
                        "historyWindowDays", 90),
                null,
                now.plusSeconds(1));
        ruleConfigRepository.saveAndFlush(entity);

        ConfigSnapshot after = configReader.readSnapshot();
        Map<RuleCode, RuleResult> evalAfter = fraudRuleEngine
                .evaluate(buildContext(customer, "60000.00", "Jewel Palace", "Chennai", now.plusSeconds(2), after))
                .stream()
                .collect(Collectors.toMap(RuleResult::code, r -> r));
        assertThat(evalAfter.get(RuleCode.HIGH_VALUE).triggered()).isFalse();
        assertThat(after.rule(RuleCode.HIGH_VALUE).weight()).isEqualTo(10);
        // Previously captured snapshot remains immutable and reflects the exact config used
        assertThat(before.rule(RuleCode.HIGH_VALUE).weight()).isEqualTo(30);
        assertThat(FraudRuleConfigReader.toHighValueParams(before.rule(RuleCode.HIGH_VALUE)).absoluteLimit())
                .isEqualByComparingTo("50000.00");
    }

    private Map<RuleCode, RuleResult> evaluateAll(
            TestDataBuilders.TestCustomer customer,
            String amount,
            String merchant,
            String location,
            Instant now) {
        ConfigSnapshot snapshot = configReader.readSnapshot();
        RuleContext ctx = buildContext(customer, amount, merchant, location, now, snapshot);
        return fraudRuleEngine.evaluate(ctx).stream()
                .collect(Collectors.toMap(RuleResult::code, r -> r));
    }

    private RuleContext buildContext(
            TestDataBuilders.TestCustomer customer,
            String amount,
            String merchant,
            String location,
            Instant now,
            ConfigSnapshot snapshot) {
        CandidateTransaction candidate = new CandidateTransaction(
                customer.customerId(),
                new BigDecimal(amount),
                merchant,
                TextNormalizer.normalize(merchant),
                "UPI",
                location,
                TextNormalizer.normalize(location),
                now);
        CustomerSnapshot customerSnapshot = new CustomerSnapshot(
                customer.customerId(),
                customer.registeredLocation(),
                TextNormalizer.normalize(customer.registeredLocation()));
        return new RuleContext(candidate, customerSnapshot, snapshot, historyPort, now);
    }
}
