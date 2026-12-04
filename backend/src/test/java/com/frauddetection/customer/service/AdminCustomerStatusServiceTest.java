package com.frauddetection.customer.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.service.UserAccountStatusService;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.dto.AdminCustomerListItem;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminCustomerStatusServiceTest {

    @Mock
    private CustomerProfileRepository customerProfileRepository;

    @Mock
    private UserAccountStatusService userAccountStatusService;

    @Mock
    private CustomerSimulationControlPort simulationControlPort;

    @Mock
    private CustomerTransactionStatsPort transactionStatsPort;

    @Mock
    private CustomerAlertCountPort alertCountPort;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private AdminCustomerStatusService service;

    @Test
    void disableStopsSimulationAndAuditsBeforeAfter() {
        UUID customerId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        CustomerProfile profile = new CustomerProfile(customerId, userId, "Chennai", Instant.parse("2026-12-01T00:00:00Z"));

        when(customerProfileRepository.findById(customerId)).thenReturn(Optional.of(profile));
        when(userAccountStatusService.updateEnabled(userId, false))
                .thenReturn(new UserAccountStatusService.StatusChange(userId, "Asha", "asha@example.test", true, false));
        when(transactionStatsPort.countByCustomerIds(Set.of(customerId))).thenReturn(Map.of(customerId, 4L));
        when(alertCountPort.countByCustomerIds(Set.of(customerId))).thenReturn(Map.of(customerId, 1L));

        AdminCustomerListItem result = service.updateStatus(customerId, false, actorId, "admin@example.test");

        assertThat(result.enabled()).isFalse();
        assertThat(result.transactionCount()).isEqualTo(4L);
        assertThat(result.alertCount()).isEqualTo(1L);
        verify(simulationControlPort).stopIfRunning(customerId);
        verify(auditService).record(
                eq(AuditAction.CUSTOMER_STATUS_CHANGED),
                eq(actorId),
                eq("admin@example.test"),
                eq("ADMIN"),
                eq("CUSTOMER"),
                eq(customerId.toString()),
                eq(Map.of("before", Map.of("enabled", true), "after", Map.of("enabled", false))));
    }

    @Test
    void enableDoesNotStopSimulationAndThrowsNotFoundForMissingCustomer() {
        UUID missingId = UUID.randomUUID();
        when(customerProfileRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateStatus(missingId, true, UUID.randomUUID(), "admin@example.test"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NOT_FOUND);
        verifyNoInteractions(simulationControlPort);
    }
}
