package com.frauddetection.notification;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.notification.domain.Notification;
import com.frauddetection.notification.service.NotificationService;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationModuleIT extends AbstractIntegrationTest {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private AlertService alertService;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;

    @Test
    void persistsNotificationsAndUpdatesReadStateInPostgres() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("notif.mod@example.test")
                .registeredLocation("Chennai")
                .build());

        FraudAlert alert1 = insertAlert(customer.customerId(), new BigDecimal("35000.00"), "Metro Mart",
                (short) 45, RiskClassification.SUSPICIOUS, TransactionStatus.FLAGGED);
        FraudAlert alert2 = insertAlert(customer.customerId(), new BigDecimal("75000.00"), "Jewel Palace",
                (short) 80, RiskClassification.HIGH_RISK, TransactionStatus.BLOCKED);

        Notification n1 = notificationService.createFor(
                customer.customerId(), alert1.getId(), alert1.getTransactionId(),
                RiskClassification.SUSPICIOUS, new BigDecimal("35000.00"), "Metro Mart");
        Notification n2 = notificationService.createFor(
                customer.customerId(), alert2.getId(), alert2.getTransactionId(),
                RiskClassification.HIGH_RISK, new BigDecimal("75000.00"), "Jewel Palace");

        assertThat(notificationService.countUnread(customer.customerId())).isEqualTo(2);
        assertThat(notificationService.listForCustomer(customer.customerId(), true, PageRequest.of(0, 10))
                .getTotalElements()).isEqualTo(2);

        Notification marked = notificationService.markAsRead(n1.getId(), customer.customerId());
        assertThat(marked.isRead()).isTrue();
        assertThat(marked.getReadAt()).isNotNull();
        assertThat(notificationService.countUnread(customer.customerId())).isEqualTo(1);

        int updatedCount = notificationService.markAllAsRead(customer.customerId());
        assertThat(updatedCount).isEqualTo(1);
        assertThat(notificationService.countUnread(customer.customerId())).isZero();
        assertThat(n2.getMessage()).isEqualTo("Your payment of ₹75000.00 to Jewel Palace was blocked as high risk.");
    }

    private FraudAlert insertAlert(
            UUID customerId,
            BigDecimal amount,
            String merchant,
            short score,
            RiskClassification classification,
            TransactionStatus status) {
        Instant now = clock.instant();
        UUID txId = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txId,
                customerId,
                amount,
                merchant,
                TransactionType.CARD,
                "Mumbai",
                now,
                status,
                (int) score,
                com.frauddetection.transaction.domain.RiskClassification.valueOf(classification.name()),
                TransactionSource.MANUAL,
                now));
        RiskAssessment assessment = riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(),
                txId,
                score,
                score,
                classification,
                List.of(),
                "Assessment",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        return alertService.createFor(txId, customerId, assessment.getId(), score, classification);
    }
}
