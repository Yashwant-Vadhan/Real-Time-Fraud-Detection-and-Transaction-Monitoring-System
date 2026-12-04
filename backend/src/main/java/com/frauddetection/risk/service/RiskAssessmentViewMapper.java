package com.frauddetection.risk.service;

import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.dto.RiskAssessmentView;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * Maps persisted {@link RiskAssessment} entities to role-specific {@link RiskAssessmentView} DTOs
 * per DESIGN §4.4, §10.2, D-25, and FR-RSK-05.
 * <p>
 * Both projections expose {@code riskScore} as a deterministic rule-based indicator (0..100),
 * not a probability of fraud. Customer views strictly omit thresholds, baselines, weights,
 * contributions, raw scores, technical reasons, evidence, explanations, and configuration snapshots.
 */
@Component
public class RiskAssessmentViewMapper {

    /**
     * Maps {@code assessment} to the customer-safe view used by C4, C5, and C7.
     */
    public RiskAssessmentView toCustomerView(RiskAssessment assessment) {
        Objects.requireNonNull(assessment, "assessment must not be null");
        List<RiskAssessmentView.TriggeredRuleView> rules = assessment.getTriggeredRules().stream()
                .map(r -> RiskAssessmentView.TriggeredRuleView.forCustomer(
                        r.ruleCode(),
                        r.ruleName(),
                        r.customerSummary()))
                .toList();
        return RiskAssessmentView.forCustomer(
                assessment.getRiskScore(),
                assessment.getClassification().name(),
                rules,
                assessment.getAssessedAt());
    }

    /**
     * Maps {@code assessment} to the full admin view used by D5, D7, and D11.
     */
    public RiskAssessmentView toAdminView(RiskAssessment assessment) {
        Objects.requireNonNull(assessment, "assessment must not be null");
        List<RiskAssessmentView.TriggeredRuleView> rules = assessment.getTriggeredRules().stream()
                .map(r -> RiskAssessmentView.TriggeredRuleView.forAdmin(
                        r.ruleCode(),
                        r.ruleName(),
                        r.weight(),
                        r.contribution(),
                        r.reason(),
                        r.customerSummary(),
                        r.evidence()))
                .toList();
        return RiskAssessmentView.forAdmin(
                assessment.getRiskScore(),
                assessment.getRawScore(),
                assessment.getClassification().name(),
                assessment.getExplanation(),
                rules,
                assessment.getAssessedAt(),
                assessment.getConfigSnapshot());
    }
}
