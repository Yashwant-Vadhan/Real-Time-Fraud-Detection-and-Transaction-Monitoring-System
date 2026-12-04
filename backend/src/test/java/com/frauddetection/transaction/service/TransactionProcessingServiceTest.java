package com.frauddetection.transaction.service;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.customer.service.CustomerService;
import com.frauddetection.notification.service.NotificationService;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.ScreeningTransactionStatus;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.service.RiskAssessmentQueryService;
import com.frauddetection.risk.service.RiskScreeningService;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionProcessingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T09:15:30Z");

    @Mock
    private CustomerService customerService;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private RiskScreeningService riskScreeningService;

    @Mock
    private RiskAssessmentQueryService riskAssessmentQueryService;

    @Mock
    private AlertService alertService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private AuditService auditService;

    private TransactionProcessingService processingService;

    @BeforeEach
    void setUp() {
        processingService = new TransactionProcessingService(
                customerService,
                transactionRepository,
                riskScreeningService,
                riskAssessmentQueryService,
                alertService,
                notificationService,
                auditService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void locksCustomerFirstNormalizesScreensAndPersistsAtomically() {
        UUID customerId = UUID.randomUUID();
        var summary = new CustomerQueryService.CustomerSummaryView(customerId, UUID.randomUUID(), "  Chennai ");
        AssessmentConfigSnapshot snapshot = new AssessmentConfigSnapshot(
                null,
                new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60));
        var outcome = new RiskScreeningService.ScreeningOutcome(
                0,
                0,
                com.frauddetection.risk.domain.RiskClassification.NORMAL,
                ScreeningTransactionStatus.APPROVED,
                List.of(),
                "Risk score 0/100 (NORMAL); status APPROVED. No rules triggered.",
                snapshot,
                NOW);

        when(customerService.lockForUpdate(customerId)).thenReturn(summary);
        when(riskScreeningService.screen(any())).thenReturn(outcome);
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(riskScreeningService.persistAssessment(any(), eq(outcome)))
                .thenReturn(new RiskAssessmentView(0, null, "NORMAL", null, List.of(), NOW, null));

        TransactionDetailResponse response = processingService.process(new ProcessTransactionCommand(
                customerId,
                new BigDecimal("2500.5"),
                "  Fresh   Mart ",
                TransactionType.UPI,
                "  Chennai  ",
                TransactionSource.MANUAL));

        ArgumentCaptor<RiskScreeningService.ScreeningRequest> reqCaptor =
                ArgumentCaptor.forClass(RiskScreeningService.ScreeningRequest.class);
        InOrder order = inOrder(customerService, riskScreeningService, transactionRepository);
        order.verify(customerService).lockForUpdate(customerId);
        order.verify(riskScreeningService).screen(reqCaptor.capture());
        order.verify(transactionRepository).save(any(Transaction.class));
        order.verify(riskScreeningService).persistAssessment(any(), eq(outcome));

        RiskScreeningService.ScreeningRequest req = reqCaptor.getValue();
        assertThat(req.amount()).isEqualTo(new BigDecimal("2500.50"));
        assertThat(req.merchantName()).isEqualTo("Fresh   Mart");
        assertThat(req.merchantNormalized()).isEqualTo("fresh mart");
        assertThat(req.location()).isEqualTo("Chennai");
        assertThat(req.locationNormalized()).isEqualTo("chennai");
        assertThat(req.customerRegisteredLocation()).isEqualTo("Chennai");
        assertThat(req.customerRegisteredLocationNormalized()).isEqualTo("chennai");

        assertThat(response.customerId()).isEqualTo(customerId);
        assertThat(response.amount()).isEqualByComparingTo("2500.50");
        assertThat(response.currency()).isEqualTo("INR");
        assertThat(response.merchantName()).isEqualTo("Fresh   Mart");
        assertThat(response.status()).isEqualTo(TransactionStatus.APPROVED);
        assertThat(response.riskScore()).isZero();
        assertThat(response.riskClassification()).isEqualTo(RiskClassification.NORMAL);
        assertThat(response.transactionTimestamp()).isEqualTo(NOW);
        assertThat(response.alertId()).isNull();
    }

    @Test
    void mapsHighRiskBlockedOutcomeOntoPersistedTransaction() {
        UUID customerId = UUID.randomUUID();
        var summary = new CustomerQueryService.CustomerSummaryView(customerId, UUID.randomUUID(), "Chennai");
        AssessmentConfigSnapshot snapshot = new AssessmentConfigSnapshot(
                null,
                new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60));
        var outcome = new RiskScreeningService.ScreeningOutcome(
                65,
                65,
                com.frauddetection.risk.domain.RiskClassification.HIGH_RISK,
                ScreeningTransactionStatus.BLOCKED,
                List.of(),
                "Risk score 65/100 (HIGH_RISK); status BLOCKED.",
                snapshot,
                NOW);

        when(customerService.lockForUpdate(customerId)).thenReturn(summary);
        when(riskScreeningService.screen(any())).thenReturn(outcome);
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(riskScreeningService.persistAssessment(any(), eq(outcome)))
                .thenReturn(new RiskAssessmentView(65, null, "HIGH_RISK", null, List.of(), NOW, null));
        UUID assessmentId = UUID.randomUUID();
        UUID alertId = UUID.randomUUID();
        when(riskAssessmentQueryService.findAssessmentIdByTransactionId(any()))
                .thenReturn(Optional.of(assessmentId));
        when(alertService.createAlertSummaryFor(any(), eq(customerId), eq(assessmentId), anyShort(),
                eq(com.frauddetection.risk.domain.RiskClassification.HIGH_RISK)))
                .thenReturn(new AlertSummaryView(
                        alertId, UUID.randomUUID(), customerId, assessmentId,
                        (short) 65, com.frauddetection.risk.domain.RiskClassification.HIGH_RISK,
                        AlertSeverity.URGENT, InvestigationStatus.UNDER_INVESTIGATION, NOW, NOW));

        TransactionDetailResponse response = processingService.process(new ProcessTransactionCommand(
                customerId,
                new BigDecimal("120000.00"),
                "Luxury Store",
                TransactionType.CARD,
                "Dubai",
                TransactionSource.MANUAL));

        assertThat(response.status()).isEqualTo(TransactionStatus.BLOCKED);
        assertThat(response.riskScore()).isEqualTo(65);
        assertThat(response.riskClassification()).isEqualTo(RiskClassification.HIGH_RISK);
        assertThat(response.alertId()).isEqualTo(alertId);
        verify(notificationService).createFor(
                eq(customerId), eq(alertId), any(),
                eq(com.frauddetection.risk.domain.RiskClassification.HIGH_RISK),
                eq(new BigDecimal("120000.00")), eq("Luxury Store"));
        verify(auditService).record(any());
    }
}
