package com.frauddetection.risk.repository;

import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot.RuleConfigSnapshot;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot.RuleParamsSnapshot;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot.RuleSetSnapshot;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot.ThresholdsSnapshot;
import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.RuleEvidenceSnapshot;
import com.frauddetection.risk.domain.TriggeredRuleSnapshot;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RiskAssessmentRepositoryIT extends AbstractIntegrationTest {

    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;

    @Test
    void roundTripsTriggeredRulesAndConfigSnapshotWithoutLoss() {
        var customer = testData.insertCustomer(testData.user().build());
        UUID transactionId = testData.insertTransaction(testData.transaction(customer.customerId()).build());

        TriggeredRuleSnapshot ruleSnapshot = new TriggeredRuleSnapshot(
                "HIGH_VALUE",
                "High-value transaction",
                30,
                30,
                "Amount ₹75,000.00 exceeds the absolute limit ₹50,000.00.",
                "This amount is unusually high.",
                new RuleEvidenceSnapshot(
                        "75000.00",
                        "50000.00",
                        List.of("ABSOLUTE_LIMIT"),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null));

        AssessmentConfigSnapshot configSnapshot = new AssessmentConfigSnapshot(
                new RuleSetSnapshot(
                        new RuleConfigSnapshot(true, 30, new RuleParamsSnapshot(
                                new BigDecimal("50000.00"), new BigDecimal("1.5"), 5, 90,
                                null, null, null, null, null, null, null, null, null)),
                        new RuleConfigSnapshot(true, 25, new RuleParamsSnapshot(
                                null, null, null, null, 3, 300, BigDecimal.ZERO,
                                null, null, null, null, null, null)),
                        new RuleConfigSnapshot(true, 20, new RuleParamsSnapshot(
                                null, null, 5, null, null, null, null,
                                new BigDecimal("3.0"), 90, 100, new BigDecimal("20000.00"), null, null)),
                        new RuleConfigSnapshot(true, 15, new RuleParamsSnapshot(
                                null, null, null, null, null, null, null,
                                null, null, null, null, 180, null)),
                        new RuleConfigSnapshot(true, 10, new RuleParamsSnapshot(
                                null, null, null, null, null, 600, null,
                                null, null, null, null, null, 5))),
                new ThresholdsSnapshot(30, 60));

        RiskAssessment saved = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(),
                transactionId,
                (short) 30,
                30,
                RiskClassification.SUSPICIOUS,
                List.of(ruleSnapshot),
                "Amount ₹75,000.00 exceeds the absolute limit ₹50,000.00.",
                configSnapshot,
                clock.instant()));

        RiskAssessment reloaded = riskAssessmentRepository.findByTransactionId(transactionId).orElseThrow();
        assertThat(reloaded.getId()).isEqualTo(saved.getId());
        assertThat(reloaded.getRiskScore()).isEqualTo((short) 30);
        assertThat(reloaded.getRawScore()).isEqualTo(30);
        assertThat(reloaded.getClassification()).isEqualTo(RiskClassification.SUSPICIOUS);
        assertThat(reloaded.getTriggeredRules()).containsExactly(ruleSnapshot);
        assertThat(reloaded.getConfigSnapshot()).isEqualTo(configSnapshot);
    }

    @Test
    void repositoryExposesNoUpdateOrDeleteMethods() {
        List<String> methodNames = Arrays.stream(RiskAssessmentRepository.class.getMethods())
                .map(Method::getName)
                .toList();
        assertThat(methodNames).noneMatch(name -> name.startsWith("delete") || name.startsWith("update"));
    }
}
