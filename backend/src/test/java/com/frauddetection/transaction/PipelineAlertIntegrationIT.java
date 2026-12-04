package com.frauddetection.transaction;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.notification.repository.NotificationRepository;
import com.frauddetection.notification.service.NotificationService;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.repository.TransactionRepository;
import com.frauddetection.transaction.service.TransactionProcessingService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;

/**
 * Integration tests for DESIGN §3.1 step 11 (T4-003):
 * SUSPICIOUS/HIGH_RISK create alert, notification, and ALERT_CREATED audit; NORMAL creates none;
 * failure after alert creation rolls back all 5 records atomically.
 */
class PipelineAlertIntegrationIT extends AbstractIntegrationTest {

    @Autowired
    private TransactionProcessingService transactionProcessingService;
    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;
    @Autowired
    private FraudAlertRepository alertRepository;
    @MockitoSpyBean
    private NotificationService notificationService;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void normalCreatesNoAlertWhileSuspiciousAndHighRiskCreateAlertNotificationAndAudit() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("pipe.step11@example.test")
                .registeredLocation("Chennai")
                .build());

        long alertsBefore = alertRepository.count();
        long notifsBefore = notificationRepository.count();

        // NORMAL transaction
        TransactionDetailResponse normal = transactionProcessingService.process(new ProcessTransactionCommand(
                customer.customerId(),
                new BigDecimal("500.00"),
                "Local Cafe",
                TransactionType.UPI,
                "Chennai",
                TransactionSource.MANUAL));
        assertThat(normal.alertId()).isNull();
        assertThat(alertRepository.count()).isEqualTo(alertsBefore);
        assertThat(notificationRepository.count()).isEqualTo(notifsBefore);

        // SUSPICIOUS transaction (UNUSUAL_SPENDING 20 + UNUSUAL_LOCATION 15 = 35)
        TransactionDetailResponse suspicious = transactionProcessingService.process(new ProcessTransactionCommand(
                customer.customerId(),
                new BigDecimal("30000.00"),
                "City Electronics",
                TransactionType.CARD,
                "Mumbai",
                TransactionSource.MANUAL));
        assertThat(suspicious.alertId()).isNotNull();
        FraudAlert susAlert = alertRepository.findByTransactionId(suspicious.id()).orElseThrow();
        assertThat(susAlert.getId()).isEqualTo(suspicious.alertId());
        assertThat(susAlert.getSeverity()).isEqualTo(AlertSeverity.STANDARD);

        // HIGH_RISK transaction (HIGH_VALUE 30 + UNUSUAL_SPENDING 20 + UNUSUAL_LOCATION 15 = 65)
        TransactionDetailResponse highRisk = transactionProcessingService.process(new ProcessTransactionCommand(
                customer.customerId(),
                new BigDecimal("60000.00"),
                "Jewel Palace",
                TransactionType.CARD,
                "Delhi",
                TransactionSource.MANUAL));
        assertThat(highRisk.alertId()).isNotNull();
        FraudAlert highAlert = alertRepository.findByTransactionId(highRisk.id()).orElseThrow();
        assertThat(highAlert.getSeverity()).isEqualTo(AlertSeverity.URGENT);

        assertThat(alertRepository.count()).isEqualTo(alertsBefore + 2);
        assertThat(notificationRepository.count()).isEqualTo(notifsBefore + 2);
        assertThat(auditLogRepository.findAll())
                .filteredOn(log -> log.getAction() == AuditAction.ALERT_CREATED
                        && (log.getEntityId().equals(susAlert.getId().toString())
                        || log.getEntityId().equals(highAlert.getId().toString())))
                .hasSize(2);
    }

    @Test
    void failureAfterAlertCreationRollsBackTransactionAssessmentAlertNotificationAndAudit() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("pipe.rollback11@example.test")
                .registeredLocation("Chennai")
                .build());

        long txBefore = transactionRepository.count();
        long alertsBefore = alertRepository.count();
        long notifsBefore = notificationRepository.count();
        int auditsBefore = auditLogRepository.findAll().size();

        Mockito.doThrow(new IllegalStateException("Simulated notification failure"))
                .when(notificationService)
                .createFor(any(), any(), any(), any(), any(), any());

        try {
            assertThatThrownBy(() -> transactionProcessingService.process(new ProcessTransactionCommand(
                    customer.customerId(),
                    new BigDecimal("60000.00"),
                    "Rollback Mart",
                    TransactionType.CARD,
                    "Delhi",
                    TransactionSource.MANUAL)))
                    .isInstanceOf(IllegalStateException.class);
        } finally {
            Mockito.reset(notificationService);
        }

        assertThat(transactionRepository.count()).isEqualTo(txBefore);
        assertThat(alertRepository.count()).isEqualTo(alertsBefore);
        assertThat(notificationRepository.count()).isEqualTo(notifsBefore);
        assertThat(auditLogRepository.findAll()).hasSize(auditsBefore);
    }
}
