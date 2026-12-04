package com.frauddetection.investigation.service;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.investigation.dto.AdminAlertListItem;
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
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAlertQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");

    @Mock
    private FraudAlertRepository alertRepository;
    @Mock
    private CustomerQueryService customerQueryService;

    private AdminAlertQueryService service;

    @BeforeEach
    void setUp() {
        service = new AdminAlertQueryService(alertRepository, customerQueryService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listAlertsBatchResolvesCustomerNames() {
        UUID customerId = UUID.randomUUID();
        FraudAlert alert = new FraudAlert(
                UUID.randomUUID(), UUID.randomUUID(), customerId, UUID.randomUUID(),
                (short) 55, RiskClassification.SUSPICIOUS, AlertSeverity.STANDARD,
                InvestigationStatus.UNDER_INVESTIGATION, NOW, NOW);

        when(alertRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(alert)));
        when(customerQueryService.findNamesByIds(Set.of(customerId)))
                .thenReturn(Map.of(customerId, "Kavya P"));

        PageResponse<AdminAlertListItem> page = service.listAlerts(
                InvestigationStatus.UNDER_INVESTIGATION, RiskClassification.SUSPICIOUS,
                customerId, NOW.minusSeconds(60), NOW.plusSeconds(60), 0, 20, "riskScore,desc");

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().getFirst().customerName()).isEqualTo("Kavya P");
        assertThat(page.content().getFirst().riskScore()).isEqualTo((short) 55);
    }

    @Test
    void rejectsUnsupportedSortAndInvalidBounds() {
        assertThatThrownBy(() -> service.listAlerts(null, null, null, null, null, 0, 20, "amount,desc"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> service.listAlerts(null, null, null, null, null, 0, 20, "createdAt,sideways"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> service.listAlerts(null, null, null, NOW, NOW.minusSeconds(5), 0, 20, null))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> service.listAlerts(null, null, null, null, null, 0, 101, null))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }
}
