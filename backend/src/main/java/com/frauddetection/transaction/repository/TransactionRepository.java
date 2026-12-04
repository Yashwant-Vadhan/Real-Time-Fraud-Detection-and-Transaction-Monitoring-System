package com.frauddetection.transaction.repository;

import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Repository for {@link Transaction} backed by the V2 composite indexes.
 */
public interface TransactionRepository extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    Optional<Transaction> findByIdAndCustomerId(UUID id, UUID customerId);

    List<Transaction> findByCustomerIdAndIdIn(UUID customerId, Collection<UUID> ids);

    long countByCustomerId(UUID customerId);

    long countByCustomerIdAndSourceNot(UUID customerId, TransactionSource excludedSource);

    long countByCustomerIdAndTransactionTimestampGreaterThanEqual(UUID customerId, Instant windowStart);

    long countByCustomerIdAndMerchantNormalizedAndAmountBetweenAndTransactionTimestampGreaterThanEqual(
            UUID customerId,
            String merchantNormalized,
            BigDecimal minAmount,
            BigDecimal maxAmount,
            Instant windowStart);

    List<Transaction> findTop5ByCustomerIdOrderByTransactionTimestampDesc(UUID customerId);

    List<Transaction> findByCustomerIdOrderByTransactionTimestampDesc(UUID customerId, Pageable pageable);

    List<Transaction> findByCustomerIdAndTransactionTimestampGreaterThanEqualOrderByTransactionTimestampDesc(
            UUID customerId,
            Instant windowStart,
            Pageable pageable);

    List<Transaction> findByCustomerIdAndStatusAndTransactionTimestampGreaterThanEqualOrderByTransactionTimestampDesc(
            UUID customerId,
            TransactionStatus status,
            Instant windowStart,
            Pageable pageable);

    @Query("""
            select t.amount from Transaction t
            where t.customerId = :customerId
              and t.status = :status
              and t.transactionTimestamp >= :windowStart
            order by t.transactionTimestamp desc
            """)
    List<BigDecimal> findAmountsByCustomerIdAndStatusSince(
            @Param("customerId") UUID customerId,
            @Param("status") TransactionStatus status,
            @Param("windowStart") Instant windowStart,
            Pageable pageable);

    @Query("""
            select max(t.amount) from Transaction t
            where t.customerId = :customerId
              and t.status = :status
              and t.transactionTimestamp >= :windowStart
            """)
    Optional<BigDecimal> findMaxAmountByCustomerIdAndStatusSince(
            @Param("customerId") UUID customerId,
            @Param("status") TransactionStatus status,
            @Param("windowStart") Instant windowStart);

    @Query("""
            select count(t) from Transaction t
            where t.customerId = :customerId
              and t.status = :status
              and t.transactionTimestamp >= :windowStart
            """)
    long countByCustomerIdAndStatusSince(
            @Param("customerId") UUID customerId,
            @Param("status") TransactionStatus status,
            @Param("windowStart") Instant windowStart);

    @Query("""
            select distinct t.locationNormalized from Transaction t
            where t.customerId = :customerId
              and t.status = :status
              and t.transactionTimestamp >= :windowStart
            """)
    Set<String> findDistinctLocationsByCustomerIdAndStatusSince(
            @Param("customerId") UUID customerId,
            @Param("status") TransactionStatus status,
            @Param("windowStart") Instant windowStart);
}
