package com.frauddetection.transaction.repository;

import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JPA {@link Specification} builders for filtered transaction queries.
 */
public final class TransactionSpecifications {

    private TransactionSpecifications() {
    }

    /**
     * Builds a customer-scoped filter specification matching DESIGN §10.4 (C3).
     * {@code from} and {@code to} bounds are inclusive.
     */
    public static Specification<Transaction> forCustomer(
            UUID customerId,
            TransactionStatus status,
            RiskClassification riskClassification,
            TransactionType transactionType,
            Instant from,
            Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("customerId"), customerId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (riskClassification != null) {
                predicates.add(cb.equal(root.get("riskClassification"), riskClassification));
            }
            if (transactionType != null) {
                predicates.add(cb.equal(root.get("transactionType"), transactionType));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("transactionTimestamp"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("transactionTimestamp"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
