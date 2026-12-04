package com.frauddetection.investigation.service;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.investigation.domain.FraudCase;
import com.frauddetection.investigation.dto.ActorSummary;
import com.frauddetection.investigation.dto.AdminAlertDetailResponse;
import com.frauddetection.investigation.dto.AdminAlertListItem;
import com.frauddetection.investigation.dto.CustomerPanelView;
import com.frauddetection.investigation.dto.FraudCaseDetailResponse;
import com.frauddetection.investigation.dto.FraudCaseListItem;
import com.frauddetection.investigation.dto.FraudCaseSummaryView;
import com.frauddetection.investigation.repository.FraudCaseRepository;
import com.frauddetection.risk.domain.RiskClassification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FraudCaseServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");

    @Mock
    private FraudCaseRepository fraudCaseRepository;
    @Mock
    private InvestigationService investigationService;
    @Mock
    private CustomerQueryService customerQueryService;
    @Mock
    private UserQueryService userQueryService;

    private FraudCaseService service;

    @BeforeEach
    void setUp() {
        service = new FraudCaseService(
                fraudCaseRepository, investigationService, customerQueryService, userQueryService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listCasesBatchResolvesCustomerAndDeciderNames() {
        UUID caseId = UUID.randomUUID();
        UUID alertId = UUID.randomUUID();
        UUID txId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        FraudCase fc = new FraudCase(
                caseId, alertId, txId, customerId, InvestigationStatus.CONFIRMED_FRAUD,
                "Confirmed fraud findings", adminId, NOW, NOW, NOW);

        when(fraudCaseRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(fc)));
        when(customerQueryService.findNamesByIds(Set.of(customerId)))
                .thenReturn(Map.of(customerId, "Asha R"));
        when(userQueryService.findNamesByIds(Set.of(adminId)))
                .thenReturn(Map.of(adminId, "Lead Admin"));

        PageResponse<FraudCaseListItem> page = service.listCases(
                InvestigationStatus.CONFIRMED_FRAUD, NOW.minusSeconds(3600), NOW.plusSeconds(3600), 0, 20);

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().getFirst().customerName()).isEqualTo("Asha R");
        assertThat(page.content().getFirst().decidedBy().name()).isEqualTo("Lead Admin");
    }

    @Test
    void listCasesRejectsInvalidDateRange() {
        assertThatThrownBy(() -> service.listCases(
                null, NOW, NOW.minusSeconds(10), 0, 20))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    @Test
    void getCaseDetailThrowsNotFoundWhenMissingAndMapsDetailWhenPresent() {
        UUID caseId = UUID.randomUUID();
        when(fraudCaseRepository.findById(caseId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getCaseDetail(caseId))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);

        UUID alertId = UUID.randomUUID();
        UUID txId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        FraudCase fc = new FraudCase(
                caseId, alertId, txId, customerId, InvestigationStatus.CONFIRMED_FRAUD,
                "Findings", adminId, NOW, NOW, NOW);
        when(fraudCaseRepository.findById(caseId)).thenReturn(Optional.of(fc));
        when(investigationService.getAlertDetail(alertId)).thenReturn(new AdminAlertDetailResponse(
                new AdminAlertListItem(
                        alertId, txId, customerId, "Asha R", (short) 70,
                        RiskClassification.HIGH_RISK, AlertSeverity.URGENT,
                        InvestigationStatus.CONFIRMED_FRAUD, NOW),
                null,
                new CustomerPanelView(customerId, "Asha R", "asha@example.com", "Chennai", 1),
                List.of(),
                List.of(),
                new FraudCaseSummaryView(
                        caseId, 1L, InvestigationStatus.CONFIRMED_FRAUD,
                        "Findings", new ActorSummary(adminId, "Lead Admin"), NOW)));

        FraudCaseDetailResponse detail = service.getCaseDetail(caseId);
        assertThat(detail.fraudCase().caseNumber()).isEqualTo(1L);
        assertThat(detail.alert().id()).isEqualTo(alertId);
    }
}
