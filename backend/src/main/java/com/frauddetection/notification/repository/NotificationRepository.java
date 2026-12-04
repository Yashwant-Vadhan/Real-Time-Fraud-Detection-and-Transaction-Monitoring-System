package com.frauddetection.notification.repository;

import com.frauddetection.notification.domain.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByCustomerIdOrderByCreatedAtDesc(UUID customerId, Pageable pageable);

    Page<Notification> findByCustomerIdAndIsReadFalseOrderByCreatedAtDesc(UUID customerId, Pageable pageable);

    Optional<Notification> findByIdAndCustomerId(UUID id, UUID customerId);

    long countByCustomerIdAndIsReadFalse(UUID customerId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.isRead = true, n.readAt = :readAt WHERE n.customerId = :customerId AND n.isRead = false")
    int markAllReadByCustomerId(@Param("customerId") UUID customerId, @Param("readAt") Instant readAt);
}
