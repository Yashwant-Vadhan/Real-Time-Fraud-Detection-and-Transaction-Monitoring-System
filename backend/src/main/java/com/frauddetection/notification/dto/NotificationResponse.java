package com.frauddetection.notification.dto;

import com.frauddetection.notification.domain.Notification;
import com.frauddetection.notification.domain.NotificationType;

import java.time.Instant;
import java.util.UUID;

/**
 * Customer notification item payload (DESIGN §10.4 C8).
 */
public record NotificationResponse(
        UUID id,
        NotificationType type,
        String title,
        String message,
        UUID transactionId,
        UUID alertId,
        boolean read,
        Instant createdAt
) {
    /** Maps a {@link Notification} entity to a {@link NotificationResponse}. */
    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getTransactionId(),
                notification.getAlertId(),
                notification.isRead(),
                notification.getCreatedAt());
    }
}
