package com.frauddetection.risk.service;

import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.TriggeredRuleSnapshot;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persists immutable risk assessments and maps them to customer or admin views.
 */
@Service
public class RiskAssessmentService {

    private final RiskAssessmentRepository riskAssessmentRepository;

    public RiskAssessmentService(RiskAssessmentRepository riskAssessmentRepository) {
        this.riskAssessmentRepository = riskAssessmentRepository;
    }

    /**
     * Persists a baseline Phase 2 risk assessment inside the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public RiskAssessmentView recordAssessment(
            UUID transactionId,
            int riskScore,
            int rawScore,
            String classificationName,
            List<TriggeredRuleSnapshot> triggeredRules,
            String explanation,
            AssessmentConfigSnapshot configSnapshot,
            Instant assessedAt) {
        RiskClassification classification = RiskClassification.valueOf(classificationName);
        AssessmentConfigSnapshot effectiveSnapshot = configSnapshot != null
                ? configSnapshot
                : new AssessmentConfigSnapshot(null, new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60));

        RiskAssessment saved = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(),
                transactionId,
                (short) riskScore,
                rawScore,
                classification,
                triggeredRules != null ? triggeredRules : List.of(),
                explanation,
                effectiveSnapshot,
                assessedAt));

        return toCustomerView(saved);
    }

    /**
     * Maps a {@link RiskAssessment} to the customer-safe view (omits weights, reasons, raw score, snapshot).
     */
    public RiskAssessmentView toCustomerView(RiskAssessment assessment) {
        List<RiskAssessmentView.TriggeredRuleView> rules = assessment.getTriggeredRules().stream()
                .map(r -> new RiskAssessmentView.TriggeredRuleView(
                        r.ruleCode(),
                        r.ruleName(),
                        null,
                        null,
                        null,
                        r.customerSummary(),
                        null))
                .toList();
        return new RiskAssessmentView(
                assessment.getRiskScore(),
                null,
                assessment.getClassification().name(),
                null,
                rules,
                assessment.getAssessedAt(),
                null);
    }
}
