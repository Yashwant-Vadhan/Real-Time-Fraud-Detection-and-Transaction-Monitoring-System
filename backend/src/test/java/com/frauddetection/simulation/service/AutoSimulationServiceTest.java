package com.frauddetection.simulation.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.simulation.dto.AutoSimulationState;
import com.frauddetection.simulation.dto.AutoSimulationStatusResponse;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.service.TransactionProcessingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AutoSimulationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

    @Mock
    private SimulationCapService capService;

    @Mock
    private SyntheticTransactionGenerator generator;

    @Mock
    private TransactionProcessingService processingService;

    @Mock
    private CustomerQueryService customerQueryService;

    @Mock
    private UserQueryService userQueryService;

    @Mock
    private AuditService auditService;

    private SimulationProperties properties;
    private AutoSimulationService service;

    @BeforeEach
    void setUp() {
        properties = new SimulationProperties();
        properties.setMaxConcurrentRuns(2);
        service = new AutoSimulationService(
                properties,
                capService,
                generator,
                processingService,
                customerQueryService,
                userQueryService,
                auditService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @AfterEach
    void tearDown() {
        service.shutdown();
    }

    @Test
    void enforcesBoundsAndThree409ConflictCodes() {
        UUID c1 = UUID.randomUUID();
        UUID c2 = UUID.randomUUID();
        UUID c3 = UUID.randomUUID();

        assertThatThrownBy(() -> service.start(c1, 0, 5))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> service.start(c1, 5, 999))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        stubCustomer(c1);
        stubCustomer(c2);
        stubCustomer(c3);

        AutoSimulationStatusResponse started = service.start(c1, 2, 60);
        assertThat(started.state()).isEqualTo(AutoSimulationState.RUNNING);
        verify(auditService).record(
                eq(AuditAction.SIMULATION_STARTED), any(), any(), any(), eq("CUSTOMER"), eq(c1.toString()), any());

        assertThatThrownBy(() -> service.start(c1, 2, 60))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SIMULATION_ALREADY_RUNNING);

        service.start(c2, 2, 60);
        assertThatThrownBy(() -> service.start(c3, 2, 60))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SIMULATION_CAPACITY_REACHED);

        service.stop(c2);
        doThrow(new ApiException(ErrorCode.SIMULATION_CAP_REACHED, "cap reached"))
                .when(capService).ensureCapacityAvailable(c3, 2);
        assertThatThrownBy(() -> service.start(c3, 2, 60))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SIMULATION_CAP_REACHED);
    }

    @Test
    void completesAfterRequestedTicksAndRecordsErrorsSafely() {
        UUID c1 = UUID.randomUUID();
        stubCustomer(c1);
        when(capService.remainingCapacity(c1)).thenReturn(10L);
        when(generator.generate(eq(c1), eq("Chennai"), eq(List.of("Chennai"))))
                .thenReturn(new ProcessTransactionCommand(
                        c1, new BigDecimal("250.00"), "Grocery Mart", TransactionType.UPI, "Chennai",
                        TransactionSource.AUTO_SIMULATION));

        service.start(c1, 2, 60);
        AutoSimulationService.RunState run = new AutoSimulationService.RunState(
                c1, "u@example.com", "Chennai", 2, 60, NOW);
        service.executeTick(c1, run);
        assertThat(run.generated).isEqualTo(1);
        assertThat(run.state).isEqualTo(AutoSimulationState.RUNNING);

        service.executeTick(c1, run);
        assertThat(run.generated).isEqualTo(2);
        assertThat(run.state).isEqualTo(AutoSimulationState.COMPLETED);

        AutoSimulationService.RunState errRun = new AutoSimulationService.RunState(
                c1, "u@example.com", "Chennai", 3, 60, NOW);
        when(processingService.process(any())).thenThrow(new RuntimeException("db glitch"));
        service.executeTick(c1, errRun);
        assertThat(errRun.state).isEqualTo(AutoSimulationState.STOPPED);
        assertThat(errRun.lastError).isNotBlank();
    }

    private void stubCustomer(UUID customerId) {
        lenient().when(capService.remainingCapacity(customerId)).thenReturn(10L);
        lenient().when(customerQueryService.findSummaryByCustomerId(customerId))
                .thenReturn(Optional.of(new CustomerQueryService.CustomerSummaryView(customerId, customerId, "Chennai")));
        lenient().when(userQueryService.findById(customerId))
                .thenReturn(Optional.of(new UserQueryService.UserSummaryView(
                        customerId, "User", "u@example.com", "CUSTOMER", true)));
    }
}
