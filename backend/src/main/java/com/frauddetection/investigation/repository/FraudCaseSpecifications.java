package com.frauddetection.investigation.repository;

import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.investigation.domain.FraudCase;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic JPA specifications for filtering {@link FraudCase} records (DESIGN §10.5 D10).
 */
public final class FraudCaseSpecifications {

    private FraudCaseSpecifications() {
    }

    public static Specification<FraudCase> filter(
            InvestigationStatus status,
            Instant from,
            Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("decidedAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("decidedAt"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
