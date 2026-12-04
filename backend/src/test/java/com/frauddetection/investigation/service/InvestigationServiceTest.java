package com.frauddetection.investigation.service;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditCommand;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.investigation.domain.FraudCase;
import com.frauddetection.investigation.dto.AdminAlertDetailResponse;
import com.frauddetection.investigation.repository.FraudCaseRepository;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.service.AdminTransactionQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvestigationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");

    @Mock
    private AlertService alertService;
    @Mock
    private AlertQueryService alertQueryService;
    @Mock
    private FraudCaseRepository fraudCaseRepository;
    @Mock
    private InvestigationNoteService noteService;
    @Mock
    private AdminTransactionQueryService adminTransactionQueryService;
    @Mock
    private CustomerQueryService customerQueryService;
    @Mock
    private UserQueryService userQueryService;
    @Mock
    private AuditService auditService;

    private InvestigationService service;
    private UUID alertId;
    private UUID txId;
    private UUID customerId;
    private UUID adminId;

    @BeforeEach
    void setUp() {
        service = new InvestigationService(
                alertService,
                alertQueryService,
                fraudCaseRepository,
                noteService,
                adminTransactionQueryService,
                customerQueryService,
                userQueryService,
                auditService,
                Clock.fixed(NOW, ZoneOffset.UTC));

        alertId = UUID.randomUUID();
        txId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        adminId = UUID.randomUUID();

        lenient().when(fraudCaseRepository.saveAndFlush(any(FraudCase.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(fraudCaseRepository.save(any(FraudCase.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(noteService.findByAlertId(alertId)).thenReturn(List.of());
        lenient().when(alertQueryService.findStatusHistoryViews(alertId)).thenReturn(List.of());
        lenient().when(adminTransactionQueryService.getDetailForAdmin(txId)).thenReturn(new TransactionDetailResponse(
                txId, customerId, "Asha", new BigDecimal("75000.00"), "INR", "Jewel Palace",
                TransactionType.CARD, "Dubai", NOW, TransactionStatus.BLOCKED, 65,
                com.frauddetection.transaction.domain.RiskClassification.HIGH_RISK,
                TransactionSource.MANUAL, null, alertId));
        lenient().when(customerQueryService.findSummaryByCustomerId(customerId))
                .thenReturn(Optional.of(new CustomerQueryService.CustomerSummaryView(customerId, UUID.randomUUID(), "Chennai")));
        lenient().when(userQueryService.findById(adminId))
                .thenReturn(Optional.of(new UserQueryService.UserSummaryView(adminId, "Admin", "admin@example.com", "ADMIN", true)));
        lenient().when(userQueryService.findNamesByIds(any())).thenReturn(Map.of(adminId, "Admin"));
        lenient().when(adminTransactionQueryService.countByCustomerId(customerId)).thenReturn(3L);
    }

    @Test
    void confirmsFraudCreatesCaseRecordsHistoryAndAudits() {
        when(alertQueryService.findById(alertId)).thenReturn(Optional.of(newAlert(InvestigationStatus.UNDER_INVESTIGATION)));
        when(alertService.transitionInvestigationStatus(
                eq(alertId), eq(adminId), eq(InvestigationStatus.CONFIRMED_FRAUD), any(), eq(NOW)))
                .thenReturn(newAlert(InvestigationStatus.CONFIRMED_FRAUD));
        when(fraudCaseRepository.findByAlertId(alertId)).thenReturn(Optional.empty());

        AdminAlertDetailResponse res = service.changeStatus(
                alertId, adminId, InvestigationStatus.CONFIRMED_FRAUD,
                "Cardholder confirmed unauthorized transaction.", null);

        assertThat(res.alert().investigationStatus()).isEqualTo(InvestigationStatus.CONFIRMED_FRAUD);
        assertThat(res.fraudCase()).isNotNull();
        assertThat(res.fraudCase().status()).isEqualTo(InvestigationStatus.CONFIRMED_FRAUD);
        assertThat(res.fraudCase().finalFindings()).isEqualTo("Cardholder confirmed unauthorized transaction.");

        ArgumentCaptor<AuditCommand> auditCaptor = ArgumentCaptor.forClass(AuditCommand.class);
        verify(auditService).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().action()).isEqualTo(AuditAction.ALERT_STATUS_CHANGED);
        assertThat(auditCaptor.getValue().details()).containsEntry("toStatus", "CONFIRMED_FRAUD");
    }

    @Test
    void reopenRetainsPreviousFindingsAndSetsStatusToUnderInvestigation() {
        FraudCase existingCase = new FraudCase(
                UUID.randomUUID(), alertId, txId, customerId, InvestigationStatus.FALSE_POSITIVE,
                "Initial findings text", adminId, NOW.minusSeconds(300), NOW.minusSeconds(300), NOW.minusSeconds(300));
        when(alertQueryService.findById(alertId)).thenReturn(Optional.of(newAlert(InvestigationStatus.FALSE_POSITIVE)));
        when(alertService.transitionInvestigationStatus(
                eq(alertId), eq(adminId), eq(InvestigationStatus.UNDER_INVESTIGATION), any(), eq(NOW)))
                .thenReturn(newAlert(InvestigationStatus.UNDER_INVESTIGATION));
        when(fraudCaseRepository.findByAlertId(alertId)).thenReturn(Optional.of(existingCase));

        AdminAlertDetailResponse res = service.changeStatus(
                alertId, adminId, InvestigationStatus.UNDER_INVESTIGATION,
                null, "New evidence submitted");

        assertThat(res.alert().investigationStatus()).isEqualTo(InvestigationStatus.UNDER_INVESTIGATION);
        assertThat(res.fraudCase().status()).isEqualTo(InvestigationStatus.UNDER_INVESTIGATION);
        assertThat(res.fraudCase().finalFindings()).isEqualTo("Initial findings text");
    }

    @Test
    void illegalAndNoOpTransitionsThrowConflict() {
        assertIllegal(InvestigationStatus.UNDER_INVESTIGATION, InvestigationStatus.UNDER_INVESTIGATION);
        assertIllegal(InvestigationStatus.CONFIRMED_FRAUD, InvestigationStatus.CONFIRMED_FRAUD);
        assertIllegal(InvestigationStatus.FALSE_POSITIVE, InvestigationStatus.FALSE_POSITIVE);
        assertIllegal(InvestigationStatus.CONFIRMED_FRAUD, InvestigationStatus.FALSE_POSITIVE);
        assertIllegal(InvestigationStatus.FALSE_POSITIVE, InvestigationStatus.CONFIRMED_FRAUD);
    }

    @Test
    void invalidFindingsOrReasonLengthThrowsValidationError() {
        when(alertQueryService.findById(alertId)).thenReturn(Optional.of(newAlert(InvestigationStatus.UNDER_INVESTIGATION)));

        assertThatThrownBy(() -> service.changeStatus(
                alertId, adminId, InvestigationStatus.CONFIRMED_FRAUD, "short", null))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        when(alertQueryService.findById(alertId)).thenReturn(Optional.of(newAlert(InvestigationStatus.CONFIRMED_FRAUD)));

        assertThatThrownBy(() -> service.changeStatus(
                alertId, adminId, InvestigationStatus.UNDER_INVESTIGATION, null, "no"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    private void assertIllegal(InvestigationStatus from, InvestigationStatus to) {
        when(alertQueryService.findById(alertId)).thenReturn(Optional.of(newAlert(from)));
        assertThatThrownBy(() -> service.changeStatus(
                alertId, adminId, to, "Valid findings text 123", "Valid reason text"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_STATUS_TRANSITION);
    }

    private AlertSummaryView newAlert(InvestigationStatus status) {
        return new AlertSummaryView(
                alertId, txId, customerId, UUID.randomUUID(),
                (short) 65, RiskClassification.HIGH_RISK, AlertSeverity.URGENT,
                status, NOW.minusSeconds(600), NOW.minusSeconds(600));
    }
}
