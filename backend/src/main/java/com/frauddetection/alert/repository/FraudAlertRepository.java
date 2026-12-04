package com.frauddetection.alert.repository;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FraudAlertRepository extends JpaRepository<FraudAlert, UUID>, JpaSpecificationExecutor<FraudAlert> {

    Optional<FraudAlert> findByTransactionId(UUID transactionId);

    List<FraudAlert> findByTransactionIdIn(Collection<UUID> transactionIds);

    Optional<FraudAlert> findByIdAndCustomerId(UUID id, UUID customerId);

    Page<FraudAlert> findByCustomerId(UUID customerId, Pageable pageable);

    Page<FraudAlert> findByCustomerIdAndInvestigationStatus(
            UUID customerId,
            InvestigationStatus investigationStatus,
            Pageable pageable);

    long countByInvestigationStatus(InvestigationStatus investigationStatus);

    long countByCustomerIdAndInvestigationStatus(UUID customerId, InvestigationStatus investigationStatus);

    long countByCustomerId(UUID customerId);

    @Query("""
            select a.customerId as customerId, count(a) as total
            from FraudAlert a
            where a.customerId in :customerIds
            group by a.customerId
            """)
    List<CustomerAlertCountProjection> countByCustomerIdIn(@Param("customerIds") Collection<UUID> customerIds);

    interface CustomerAlertCountProjection {
        UUID getCustomerId();

        long getTotal();
    }
}
