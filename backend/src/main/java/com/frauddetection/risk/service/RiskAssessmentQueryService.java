package com.frauddetection.risk.service;

import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Read-only query service exposing customer-safe and admin risk assessment views across module boundaries.
 */
@Service
public class RiskAssessmentQueryService {

    private final RiskAssessmentRepository riskAssessmentRepository;
    private final RiskAssessmentViewMapper viewMapper;

    public RiskAssessmentQueryService(
            RiskAssessmentRepository riskAssessmentRepository,
            RiskAssessmentViewMapper viewMapper) {
        this.riskAssessmentRepository = riskAssessmentRepository;
        this.viewMapper = viewMapper;
    }

    /** Returns the customer-safe risk assessment view for a transaction, if present (DESIGN §4.4, §10.2). */
    @Transactional(readOnly = true)
    public Optional<RiskAssessmentView> findCustomerViewByTransactionId(UUID transactionId) {
        return riskAssessmentRepository.findByTransactionId(transactionId)
                .map(viewMapper::toCustomerView);
    }

    /** Returns the full admin risk assessment view (including raw score, reasons, evidence, snapshot). */
    @Transactional(readOnly = true)
    public Optional<RiskAssessmentView> findAdminViewByTransactionId(UUID transactionId) {
        return riskAssessmentRepository.findByTransactionId(transactionId)
                .map(viewMapper::toAdminView);
    }

    /** Returns the persisted {@code RiskAssessment} id for a transaction, if present. */
    @Transactional(readOnly = true)
    public Optional<UUID> findAssessmentIdByTransactionId(UUID transactionId) {
        return riskAssessmentRepository.findByTransactionId(transactionId)
                .map(RiskAssessment::getId);
    }
}
