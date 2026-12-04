package com.frauddetection.notification.service;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.notification.domain.Notification;
import com.frauddetection.notification.domain.NotificationType;
import com.frauddetection.notification.repository.NotificationRepository;
import com.frauddetection.risk.domain.RiskClassification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");

    @Mock
    private NotificationRepository notificationRepository;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notificationRepository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createForSuspiciousMatchesDesign84TemplateWithoutThresholdsOrReasons() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        Notification n = service.createFor(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                RiskClassification.SUSPICIOUS,
                new BigDecimal("1250.5"),
                "Coffee Corner");

        assertThat(n.getType()).isEqualTo(NotificationType.ALERT_SUSPICIOUS);
        assertThat(n.getTitle()).isEqualTo("Transaction flagged for review");
        assertThat(n.getMessage())
                .isEqualTo("Your payment of ₹1250.50 to Coffee Corner was flagged for review.")
                .doesNotContain("threshold", "weight", "score", "HIGH_VALUE", "UNUSUAL_");
        assertThat(n.isRead()).isFalse();
        assertThat(n.getReadAt()).isNull();
        assertThat(n.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void createForHighRiskMatchesDesign84TemplateWithoutThresholdsOrReasons() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        Notification n = service.createFor(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                RiskClassification.HIGH_RISK,
                new BigDecimal("75000"),
                "Jewel Palace");

        assertThat(n.getType()).isEqualTo(NotificationType.ALERT_HIGH_RISK);
        assertThat(n.getTitle()).isEqualTo("Transaction blocked");
        assertThat(n.getMessage())
                .isEqualTo("Your payment of ₹75000.00 to Jewel Palace was blocked as high risk.")
                .doesNotContain("threshold", "weight", "score", "HIGH_VALUE", "UNUSUAL_");
    }

    @Test
    void createForNormalIsRejected() {
        assertThatThrownBy(() -> service.createFor(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                RiskClassification.NORMAL,
                new BigDecimal("100.00"),
                "Bakery"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(notificationRepository);
    }

    @Test
    void markAsReadSetsReadStateAndRejectsForeignNotification() {
        UUID customerId = UUID.randomUUID();
        UUID notificationId = UUID.randomUUID();
        Notification unread = new Notification(
                notificationId, customerId, UUID.randomUUID(), UUID.randomUUID(),
                NotificationType.ALERT_SUSPICIOUS, "Transaction flagged for review",
                "Your payment of ₹500.00 to Shop was flagged for review.", false, NOW.minusSeconds(60), null);

        when(notificationRepository.findByIdAndCustomerId(notificationId, customerId))
                .thenReturn(Optional.of(unread));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        Notification read = service.markAsRead(notificationId, customerId);
        assertThat(read.isRead()).isTrue();
        assertThat(read.getReadAt()).isEqualTo(NOW);

        UUID otherCustomer = UUID.randomUUID();
        when(notificationRepository.findByIdAndCustomerId(notificationId, otherCustomer))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.markAsRead(notificationId, otherCustomer))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);

        service.markAllAsRead(customerId);
        verify(notificationRepository).markAllReadByCustomerId(customerId, NOW);
    }
}
