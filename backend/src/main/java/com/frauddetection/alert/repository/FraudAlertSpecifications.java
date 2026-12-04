package com.frauddetection.alert.repository;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.risk.domain.RiskClassification;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Dynamic JPA specifications for filtering {@link FraudAlert} records (DESIGN §10.5 D6).
 */
public final class FraudAlertSpecifications {

    private FraudAlertSpecifications() {
    }

    public static Specification<FraudAlert> filter(
            InvestigationStatus investigationStatus,
            RiskClassification riskClassification,
            UUID customerId,
            Instant from,
            Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (investigationStatus != null) {
                predicates.add(cb.equal(root.get("investigationStatus"), investigationStatus));
            }
            if (riskClassification != null) {
                predicates.add(cb.equal(root.get("riskClassification"), riskClassification));
            }
            if (customerId != null) {
                predicates.add(cb.equal(root.get("customerId"), customerId));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
