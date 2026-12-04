package com.frauddetection.risk.repository;

import com.frauddetection.risk.domain.RiskAssessment;
import org.springframework.data.repository.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Append-only repository for {@link RiskAssessment}; intentionally exposes no update or delete methods.
 */
public interface RiskAssessmentRepository extends Repository<RiskAssessment, UUID> {

    RiskAssessment save(RiskAssessment assessment);

    Optional<RiskAssessment> findById(UUID id);

    Optional<RiskAssessment> findByTransactionId(UUID transactionId);
}
