package com.frauddetection.risk.service;

import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read-only query service exposing customer-safe and admin risk assessment views across module boundaries.
 */
@Service
public class RiskAssessmentQueryService {

    private final RiskAssessmentRepository riskAssessmentRepository;
    private final RiskAssessmentService riskAssessmentService;

    public RiskAssessmentQueryService(
            RiskAssessmentRepository riskAssessmentRepository,
            RiskAssessmentService riskAssessmentService) {
        this.riskAssessmentRepository = riskAssessmentRepository;
        this.riskAssessmentService = riskAssessmentService;
    }

    /** Returns the customer-safe risk assessment view for a transaction, if present. */
    @Transactional(readOnly = true)
    public Optional<RiskAssessmentView> findCustomerViewByTransactionId(UUID transactionId) {
        return riskAssessmentRepository.findByTransactionId(transactionId)
                .map(riskAssessmentService::toCustomerView);
    }

    /** Returns the full admin risk assessment view (including raw score, reasons, evidence, snapshot). */
    @Transactional(readOnly = true)
    public Optional<RiskAssessmentView> findAdminViewByTransactionId(UUID transactionId) {
        return riskAssessmentRepository.findByTransactionId(transactionId)
                .map(this::toAdminView);
    }

    private RiskAssessmentView toAdminView(RiskAssessment assessment) {
        List<RiskAssessmentView.TriggeredRuleView> rules = assessment.getTriggeredRules().stream()
                .map(r -> new RiskAssessmentView.TriggeredRuleView(
                        r.ruleCode(),
                        r.ruleName(),
                        r.weight(),
                        r.contribution(),
                        r.reason(),
                        r.customerSummary(),
                        r.evidence()))
                .toList();
        return new RiskAssessmentView(
                assessment.getRiskScore(),
                assessment.getRawScore(),
                assessment.getClassification().name(),
                assessment.getExplanation(),
                rules,
                assessment.getAssessedAt(),
                assessment.getConfigSnapshot());
    }
}
