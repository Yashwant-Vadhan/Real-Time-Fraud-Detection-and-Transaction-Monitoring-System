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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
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
    @Mock
    private ThreadPoolTaskScheduler fakeScheduler;

    private SimulationProperties properties;
    private AutoSimulationService service;

    @BeforeEach
    void setUp() {
        properties = new SimulationProperties();
        properties.setMaxConcurrentRuns(2);
        lenient().doAnswer(inv -> mock(ScheduledFuture.class))
                .when(fakeScheduler)
                .scheduleWithFixedDelay(any(Runnable.class), any(Instant.class), any(Duration.class));

        service = new AutoSimulationService(
                properties,
                capService,
                generator,
                processingService,
                customerQueryService,
                userQueryService,
                auditService,
                Clock.fixed(NOW, ZoneOffset.UTC),
                fakeScheduler);
    }

    @Test
    void enforcesBoundsAndThree409ConflictCodes() {
        UUID c1 = UUID.randomUUID();
        UUID c2 = UUID.randomUUID();
        UUID c3 = UUID.randomUUID();

        assertThat(service.status(c1).state()).isEqualTo(AutoSimulationState.IDLE);
        assertThat(service.stop(c1).state()).isEqualTo(AutoSimulationState.IDLE);

        assertThatThrownBy(() -> service.start(c1, 0, 5))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> service.start(c1, 5, 999))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        stubCustomer(c1, true);
        stubCustomer(c2, true);
        stubCustomer(c3, true);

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

        AutoSimulationStatusResponse stopped = service.stop(c2);
        assertThat(stopped.state()).isEqualTo(AutoSimulationState.STOPPED);

        doThrow(new ApiException(ErrorCode.SIMULATION_CAP_REACHED, "cap reached"))
                .when(capService).ensureCapacityAvailable(c3, 2);
        assertThatThrownBy(() -> service.start(c3, 2, 60))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SIMULATION_CAP_REACHED);
    }

    @Test
    void completesAfterScheduledTicksAndHandlesErrors() {
        UUID c1 = UUID.randomUUID();
        stubCustomer(c1, true);
        when(capService.remainingCapacity(c1)).thenReturn(10L);
        when(generator.generate(eq(c1), eq("Chennai"), eq(List.of("Chennai"))))
                .thenReturn(new ProcessTransactionCommand(
                        c1, new BigDecimal("250.00"), "Grocery Mart", TransactionType.UPI, "Chennai",
                        TransactionSource.AUTO_SIMULATION));

        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(fakeScheduler)
                .scheduleWithFixedDelay(any(Runnable.class), eq(NOW.plusSeconds(10)), eq(Duration.ofSeconds(10)));

        service.start(c1, 2, 10);

        ArgumentCaptor<Runnable> tickCaptor = ArgumentCaptor.forClass(Runnable.class);
        verify(fakeScheduler).scheduleWithFixedDelay(tickCaptor.capture(), eq(NOW.plusSeconds(10)), eq(Duration.ofSeconds(10)));

        Runnable tick = tickCaptor.getValue();
        tick.run();
        assertThat(service.status(c1).generated()).isEqualTo(1);
        assertThat(service.status(c1).state()).isEqualTo(AutoSimulationState.RUNNING);

        tick.run();
        assertThat(service.status(c1).generated()).isEqualTo(2);
        assertThat(service.status(c1).state()).isEqualTo(AutoSimulationState.COMPLETED);
        verify(future).cancel(false);

        UUID c2 = UUID.randomUUID();
        stubCustomer(c2, true);
        when(capService.remainingCapacity(c2)).thenReturn(10L);
        when(generator.generate(eq(c2), eq("Chennai"), eq(List.of("Chennai"))))
                .thenReturn(new ProcessTransactionCommand(
                        c2, new BigDecimal("250.00"), "Grocery Mart", TransactionType.UPI, "Chennai",
                        TransactionSource.AUTO_SIMULATION));
        when(processingService.process(any())).thenThrow(new RuntimeException("db glitch"));

        service.start(c2, 3, 10);
        verify(fakeScheduler, org.mockito.Mockito.times(2))
                .scheduleWithFixedDelay(tickCaptor.capture(), eq(NOW.plusSeconds(10)), eq(Duration.ofSeconds(10)));
        tickCaptor.getValue().run();
        assertThat(service.status(c2).state()).isEqualTo(AutoSimulationState.STOPPED);
        assertThat(service.status(c2).lastError()).isNotBlank();
    }

    @Test
    void stopsWhenAccountDisabledOrCapReachedMidRunOrOnShutdown() {
        UUID disabledCustomer = UUID.randomUUID();
        UUID userId = stubCustomer(disabledCustomer, true);
        ScheduledFuture<?> future1 = mock(ScheduledFuture.class);
        doReturn(future1).when(fakeScheduler)
                .scheduleWithFixedDelay(any(Runnable.class), any(Instant.class), any(Duration.class));

        service.start(disabledCustomer, 5, 10);
        ArgumentCaptor<Runnable> tickCaptor = ArgumentCaptor.forClass(Runnable.class);
        verify(fakeScheduler).scheduleWithFixedDelay(tickCaptor.capture(), any(Instant.class), any(Duration.class));

        when(userQueryService.findById(userId)).thenReturn(Optional.of(
                new UserQueryService.UserSummaryView(userId, "User", "u@example.com", "CUSTOMER", false)));
        tickCaptor.getValue().run();
        assertThat(service.status(disabledCustomer).state()).isEqualTo(AutoSimulationState.STOPPED);
        assertThat(service.status(disabledCustomer).lastError()).contains("disabled");
        verify(auditService).record(
                eq(AuditAction.SIMULATION_STOPPED), any(), any(), any(), eq("CUSTOMER"),
                eq(disabledCustomer.toString()), eq(Map.of("reason", "ACCOUNT_DISABLED", "generated", 0)));

        UUID cappedCustomer = UUID.randomUUID();
        stubCustomer(cappedCustomer, true);
        when(capService.remainingCapacity(cappedCustomer)).thenReturn(0L);
        service.start(cappedCustomer, 5, 10);
        verify(fakeScheduler, org.mockito.Mockito.times(2))
                .scheduleWithFixedDelay(tickCaptor.capture(), any(Instant.class), any(Duration.class));
        tickCaptor.getValue().run();
        assertThat(service.status(cappedCustomer).state()).isEqualTo(AutoSimulationState.STOPPED);
        assertThat(service.status(cappedCustomer).lastError()).contains("cap");
        verify(auditService).record(
                eq(AuditAction.SIMULATION_STOPPED), any(), any(), any(), eq("CUSTOMER"),
                eq(cappedCustomer.toString()), eq(Map.of("reason", "CAP_REACHED", "generated", 0)));

        UUID shutdownCustomer = UUID.randomUUID();
        stubCustomer(shutdownCustomer, true);
        service.start(shutdownCustomer, 5, 10);
        assertThat(service.status(shutdownCustomer).state()).isEqualTo(AutoSimulationState.RUNNING);

        service.shutdown();
        assertThat(service.status(shutdownCustomer).state()).isEqualTo(AutoSimulationState.STOPPED);
        assertThat(service.status(shutdownCustomer).lastError()).isEqualTo("Application shutdown.");
        verify(fakeScheduler).shutdown();
    }

    private UUID stubCustomer(UUID customerId, boolean enabled) {
        UUID userId = UUID.randomUUID();
        lenient().when(capService.remainingCapacity(customerId)).thenReturn(10L);
        lenient().when(customerQueryService.findSummaryByCustomerId(customerId))
                .thenReturn(Optional.of(new CustomerQueryService.CustomerSummaryView(
                        customerId, userId, "Chennai")));
        lenient().when(userQueryService.findById(userId))
                .thenReturn(Optional.of(new UserQueryService.UserSummaryView(
                        userId, "User", "u@example.com", "CUSTOMER", enabled)));
        return userId;
    }
}
