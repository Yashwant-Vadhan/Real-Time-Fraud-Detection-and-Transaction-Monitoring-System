package com.frauddetection.notification.service;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.notification.domain.Notification;
import com.frauddetection.notification.domain.NotificationType;
import com.frauddetection.notification.repository.NotificationRepository;
import com.frauddetection.risk.domain.RiskClassification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Creates customer-safe notifications per DESIGN §8.4 and manages read state.
 */
@Service
public class NotificationService {

    static final String TITLE_SUSPICIOUS = "Transaction flagged for review";
    static final String TITLE_HIGH_RISK = "Transaction blocked";

    private final NotificationRepository notificationRepository;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    /**
     * Creates a notification for {@code SUSPICIOUS} or {@code HIGH_RISK} using DESIGN §8.4 templates.
     */
    @Transactional
    public Notification createFor(
            UUID customerId,
            UUID alertId,
            UUID transactionId,
            RiskClassification classification,
            BigDecimal amount,
            String merchantName) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(alertId, "alertId must not be null");
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(classification, "classification must not be null");
        Objects.requireNonNull(amount, "amount must not be null");

        String safeMerchant = (merchantName == null || merchantName.isBlank()) ? "merchant" : merchantName.trim();
        String formattedAmount = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();

        record Template(NotificationType type, String title, String message) {
        }
        Template template = switch (classification) {
            case SUSPICIOUS -> new Template(
                    NotificationType.ALERT_SUSPICIOUS,
                    TITLE_SUSPICIOUS,
                    "Your payment of ₹" + formattedAmount + " to " + safeMerchant + " was flagged for review.");
            case HIGH_RISK -> new Template(
                    NotificationType.ALERT_HIGH_RISK,
                    TITLE_HIGH_RISK,
                    "Your payment of ₹" + formattedAmount + " to " + safeMerchant + " was blocked as high risk.");
            case NORMAL -> throw new IllegalArgumentException(
                    "Notifications cannot be created for NORMAL risk classification");
        };

        Instant now = clock.instant();
        Notification notification = new Notification(
                UUID.randomUUID(),
                customerId,
                alertId,
                transactionId,
                template.type(),
                template.title(),
                template.message(),
                false,
                now,
                null);
        return notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public Page<Notification> listForCustomer(UUID customerId, boolean unreadOnly, Pageable pageable) {
        return unreadOnly
                ? notificationRepository.findByCustomerIdAndIsReadFalseOrderByCreatedAtDesc(customerId, pageable)
                : notificationRepository.findByCustomerIdOrderByCreatedAtDesc(customerId, pageable);
    }

    @Transactional(readOnly = true)
    public long countUnread(UUID customerId) {
        return notificationRepository.countByCustomerIdAndIsReadFalse(customerId);
    }

    @Transactional
    public Notification markAsRead(UUID notificationId, UUID customerId) {
        Notification notification = notificationRepository.findByIdAndCustomerId(notificationId, customerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Notification not found."));
        notification.markRead(clock.instant());
        return notificationRepository.save(notification);
    }

    @Transactional
    public int markAllAsRead(UUID customerId) {
        return notificationRepository.markAllReadByCustomerId(customerId, clock.instant());
    }
}
