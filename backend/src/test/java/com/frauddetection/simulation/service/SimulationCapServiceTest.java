package com.frauddetection.simulation.service;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.simulation.dto.SimulationLimitsResponse;
import com.frauddetection.transaction.service.TransactionQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SimulationCapServiceTest {

    @Mock
    private TransactionQueryService transactionQueryService;

    private SimulationProperties properties;
    private SimulationCapService service;

    @BeforeEach
    void setUp() {
        properties = new SimulationProperties();
        service = new SimulationCapService(properties, transactionQueryService);
    }

    @Test
    void returnsLimitsAndRemainingCapacityFlooredAtZero() {
        UUID customerId = UUID.randomUUID();
        when(transactionQueryService.countSimulatedByCustomerId(customerId)).thenReturn(995L, 1005L);

        SimulationLimitsResponse limits = service.getLimits(customerId);
        assertThat(limits.maxAutoCount()).isEqualTo(50);
        assertThat(limits.simulatedCap()).isEqualTo(1000);
        assertThat(limits.simulatedUsed()).isEqualTo(995L);

        assertThat(service.remainingCapacity(customerId)).isZero();
    }

    @Test
    void enforcesPerCustomerCapAtBoundary() {
        UUID customerId = UUID.randomUUID();
        when(transactionQueryService.countSimulatedByCustomerId(customerId)).thenReturn(990L, 991L, 1000L);

        assertThatCode(() -> service.ensureCapacityAvailable(customerId, 10)).doesNotThrowAnyException();

        assertThatThrownBy(() -> service.ensureCapacityAvailable(customerId, 10))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SIMULATION_CAP_REACHED);

        assertThatThrownBy(() -> service.ensureCapacityAvailable(customerId, 1))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SIMULATION_CAP_REACHED);
    }
}
