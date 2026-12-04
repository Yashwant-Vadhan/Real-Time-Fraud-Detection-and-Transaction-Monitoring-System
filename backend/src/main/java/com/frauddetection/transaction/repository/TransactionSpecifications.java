package com.frauddetection.transaction.repository;

import com.frauddetection.common.util.TextNormalizer;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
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
            addCommonFilters(predicates, root, cb, status, riskClassification, transactionType, from, to);
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /**
     * Builds an admin filter specification matching DESIGN §10.5 (D4) without cross-module SQL joins.
     */
    public static Specification<Transaction> forAdmin(
            String searchQuery,
            UUID exactTransactionId,
            Set<UUID> matchingCustomerIds,
            UUID customerId,
            TransactionStatus status,
            RiskClassification riskClassification,
            TransactionType transactionType,
            Instant from,
            Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (customerId != null) {
                predicates.add(cb.equal(root.get("customerId"), customerId));
            }
            if (searchQuery != null && !searchQuery.isBlank()) {
                List<Predicate> searchDisjuncts = new ArrayList<>();
                String normalized = TextNormalizer.normalize(searchQuery);
                searchDisjuncts.add(cb.like(root.get("merchantNormalized"), "%" + normalized + "%"));
                if (exactTransactionId != null) {
                    searchDisjuncts.add(cb.equal(root.get("id"), exactTransactionId));
                }
                if (matchingCustomerIds != null && !matchingCustomerIds.isEmpty()) {
                    searchDisjuncts.add(root.get("customerId").in(matchingCustomerIds));
                }
                predicates.add(cb.or(searchDisjuncts.toArray(Predicate[]::new)));
            }
            addCommonFilters(predicates, root, cb, status, riskClassification, transactionType, from, to);
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addCommonFilters(
            List<Predicate> predicates,
            jakarta.persistence.criteria.Root<Transaction> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            TransactionStatus status,
            RiskClassification riskClassification,
            TransactionType transactionType,
            Instant from,
            Instant to) {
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
    }
}
