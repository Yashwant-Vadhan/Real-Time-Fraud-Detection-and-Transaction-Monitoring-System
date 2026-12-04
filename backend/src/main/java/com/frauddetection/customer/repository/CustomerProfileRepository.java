package com.frauddetection.customer.repository;

import com.frauddetection.customer.domain.CustomerProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerProfileRepository extends JpaRepository<CustomerProfile, UUID> {

    Optional<CustomerProfile> findByUserId(UUID userId);

    List<CustomerProfile> findByIdIn(Collection<UUID> ids);

    List<CustomerProfile> findByUserIdIn(Collection<UUID> userIds);

    Page<CustomerProfile> findByUserIdIn(Collection<UUID> userIds, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CustomerProfile c where c.id = :id")
    Optional<CustomerProfile> findByIdForUpdate(@Param("id") UUID id);
}
