package com.frauddetection.alert.service;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.dto.CustomerAlertDetailResponse;
import com.frauddetection.alert.dto.CustomerAlertListItem;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.service.RiskAssessmentQueryService;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.service.TransactionQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerAlertQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");

    @Mock
    private FraudAlertRepository alertRepository;
    @Mock
    private CustomerQueryService customerQueryService;
    @Mock
    private TransactionQueryService transactionQueryService;
    @Mock
    private RiskAssessmentQueryService riskAssessmentQueryService;

    private CustomerAlertQueryService service;

    @BeforeEach
    void setUp() {
        service = new CustomerAlertQueryService(
                alertRepository, customerQueryService, transactionQueryService, riskAssessmentQueryService);
    }

    @Test
    void listForCustomerFiltersByStatusAndAttachesTransactionSummary() {
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID txId = UUID.randomUUID();
        FraudAlert alert = new FraudAlert(
                UUID.randomUUID(), txId, customerId, UUID.randomUUID(),
                (short) 45, RiskClassification.SUSPICIOUS, AlertSeverity.STANDARD,
                InvestigationStatus.UNDER_INVESTIGATION, NOW, NOW);

        when(customerQueryService.findCustomerIdByUserId(userId)).thenReturn(Optional.of(customerId));
        when(alertRepository.findByCustomerIdAndInvestigationStatus(
                eq(customerId), eq(InvestigationStatus.UNDER_INVESTIGATION), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(alert)));
        when(transactionQueryService.findCustomerSummariesByIds(customerId, Set.of(txId)))
                .thenReturn(Map.of(txId, new TransactionQueryService.CustomerTransactionSummaryView(
                        txId, new BigDecimal("35000.00"), "Metro Mart", NOW, TransactionStatus.FLAGGED)));

        PageResponse<CustomerAlertListItem> page = service.listForCustomer(
                userId, InvestigationStatus.UNDER_INVESTIGATION, 0, 20);

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().getFirst().transaction().merchantName()).isEqualTo("Metro Mart");
        assertThat(page.content().getFirst().transaction().status()).isEqualTo("FLAGGED");
    }

    @Test
    void getDetailThrowsNotFoundForForeignAlertAndValidatesBounds() {
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID alertId = UUID.randomUUID();
        UUID txId = UUID.randomUUID();

        when(customerQueryService.findCustomerIdByUserId(userId)).thenReturn(Optional.of(customerId));
        when(alertRepository.findByIdAndCustomerId(alertId, customerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getDetailForCustomer(userId, alertId))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);

        FraudAlert alert = new FraudAlert(
                alertId, txId, customerId, UUID.randomUUID(),
                (short) 70, RiskClassification.HIGH_RISK, AlertSeverity.URGENT,
                InvestigationStatus.UNDER_INVESTIGATION, NOW, NOW);
        when(alertRepository.findByIdAndCustomerId(alertId, customerId)).thenReturn(Optional.of(alert));
        when(transactionQueryService.findCustomerSummariesByIds(customerId, List.of(txId)))
                .thenReturn(Map.of(txId, new TransactionQueryService.CustomerTransactionSummaryView(
                        txId, new BigDecimal("75000.00"), "Jewel Palace", NOW, TransactionStatus.BLOCKED)));
        when(riskAssessmentQueryService.findCustomerViewByTransactionId(txId))
                .thenReturn(Optional.of(new RiskAssessmentView(
                        (short) 70, null, "HIGH_RISK", "Blocked", List.of(), NOW, null)));

        CustomerAlertDetailResponse detail = service.getDetailForCustomer(userId, alertId);
        assertThat(detail.riskAssessment().riskScore()).isEqualTo((short) 70);
        assertThat(detail.riskAssessment().rawScore()).isNull();

        assertThatThrownBy(() -> service.listForCustomer(userId, null, -1, 20))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }
}
