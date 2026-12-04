package com.frauddetection.transaction.service;

import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.service.CustomerService;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.service.RiskAssessmentService;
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
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionProcessingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T09:15:30Z");

    @Mock
    private CustomerService customerService;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private RiskEvaluator riskEvaluator;

    @Mock
    private RiskAssessmentService riskAssessmentService;

    private TransactionProcessingService processingService;

    @BeforeEach
    void setUp() {
        processingService = new TransactionProcessingService(
                customerService,
                transactionRepository,
                riskEvaluator,
                riskAssessmentService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void locksCustomerFirstNormalizesEvaluatesAndPersistsAtomically() {
        UUID customerId = UUID.randomUUID();
        CustomerProfile profile = new CustomerProfile(customerId, UUID.randomUUID(), "Chennai", NOW);
        when(customerService.lockForUpdate(customerId)).thenReturn(profile);
        when(riskEvaluator.evaluate(any())).thenReturn(
                new RiskEvaluator.EvaluationOutcome(0, RiskClassification.NORMAL, TransactionStatus.APPROVED, null));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(riskAssessmentService.recordAssessment(
                any(), eq(0), eq(0), eq("NORMAL"), eq(List.of()), any(), any(), eq(NOW)))
                .thenReturn(new RiskAssessmentView(0, null, "NORMAL", null, List.of(), NOW, null));

        TransactionDetailResponse response = processingService.process(new ProcessTransactionCommand(
                customerId,
                new BigDecimal("2500.5"),
                "  Fresh   Mart ",
                TransactionType.UPI,
                "  Chennai  ",
                TransactionSource.MANUAL));

        InOrder order = inOrder(customerService, riskEvaluator, transactionRepository, riskAssessmentService);
        order.verify(customerService).lockForUpdate(customerId);
        order.verify(riskEvaluator).evaluate(any());
        order.verify(transactionRepository).save(any(Transaction.class));
        order.verify(riskAssessmentService).recordAssessment(
                any(), eq(0), eq(0), eq("NORMAL"), eq(List.of()), any(), any(), eq(NOW));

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
}
