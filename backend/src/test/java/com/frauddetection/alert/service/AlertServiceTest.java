package com.frauddetection.alert.service;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.domain.InvestigationStatusHistory;
import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.alert.repository.InvestigationStatusHistoryRepository;
import com.frauddetection.risk.domain.RiskClassification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AlertServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");

    @Mock
    private FraudAlertRepository alertRepository;

    @Mock
    private InvestigationStatusHistoryRepository historyRepository;

    private AlertService alertService;
    private AlertQueryService alertQueryService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        alertService = new AlertService(alertRepository, historyRepository, clock);
        alertQueryService = new AlertQueryService(alertRepository, historyRepository);
    }

    @Test
    void createForSuspiciousCreatesStandardAlertAndInitialSystemHistory() {
        when(alertRepository.save(any(FraudAlert.class))).thenAnswer(inv -> inv.getArgument(0));
        when(historyRepository.save(any(InvestigationStatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        UUID txId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();

        FraudAlert created = alertService.createFor(txId, customerId, assessmentId, (short) 42, RiskClassification.SUSPICIOUS);

        assertThat(created.getTransactionId()).isEqualTo(txId);
        assertThat(created.getCustomerId()).isEqualTo(customerId);
        assertThat(created.getRiskAssessmentId()).isEqualTo(assessmentId);
        assertThat(created.getRiskScore()).isEqualTo((short) 42);
        assertThat(created.getRiskClassification()).isEqualTo(RiskClassification.SUSPICIOUS);
        assertThat(created.getSeverity()).isEqualTo(AlertSeverity.STANDARD);
        assertThat(created.getInvestigationStatus()).isEqualTo(InvestigationStatus.UNDER_INVESTIGATION);
        assertThat(created.getCreatedAt()).isEqualTo(NOW);
        assertThat(created.getUpdatedAt()).isEqualTo(NOW);

        ArgumentCaptor<InvestigationStatusHistory> historyCaptor =
                ArgumentCaptor.forClass(InvestigationStatusHistory.class);
        verify(historyRepository).save(historyCaptor.capture());
        InvestigationStatusHistory history = historyCaptor.getValue();
        assertThat(history.getAlertId()).isEqualTo(created.getId());
        assertThat(history.getFromStatus()).isNull();
        assertThat(history.getToStatus()).isEqualTo(InvestigationStatus.UNDER_INVESTIGATION);
        assertThat(history.getChangedBy()).isNull();
        assertThat(history.getComment()).isEqualTo(AlertService.INITIAL_SYSTEM_COMMENT);
        assertThat(history.getChangedAt()).isEqualTo(NOW);
    }

    @Test
    void createForHighRiskCreatesUrgentAlert() {
        when(alertRepository.save(any(FraudAlert.class))).thenAnswer(inv -> inv.getArgument(0));
        when(historyRepository.save(any(InvestigationStatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        FraudAlert created = alertService.createFor(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), (short) 85, RiskClassification.HIGH_RISK);

        assertThat(created.getSeverity()).isEqualTo(AlertSeverity.URGENT);
        assertThat(created.getRiskScore()).isEqualTo((short) 85);
        assertThat(created.getRiskClassification()).isEqualTo(RiskClassification.HIGH_RISK);
    }

    @Test
    void createForNormalIsRejected() {
        assertThatThrownBy(() -> alertService.createFor(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), (short) 10, RiskClassification.NORMAL))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(alertRepository, historyRepository);
    }

    @Test
    void fraudAlertExposesNoScoreOrClassificationMutators() {
        List<String> methodNames = Arrays.stream(FraudAlert.class.getDeclaredMethods())
                .map(Method::getName)
                .toList();
        assertThat(methodNames)
                .noneMatch(name -> name.startsWith("set"))
                .contains("updateInvestigationStatus");
    }

    @Test
    void batchQueryReturnsEmptyMapForEmptyInputAndMapsByTransactionId() {
        assertThat(alertQueryService.findByTransactionIds(List.of())).isEmpty();
        assertThat(alertQueryService.findByTransactionIds(null)).isEmpty();

        UUID tx1 = UUID.randomUUID();
        FraudAlert alert1 = new FraudAlert(
                UUID.randomUUID(), tx1, UUID.randomUUID(), UUID.randomUUID(),
                (short) 40, RiskClassification.SUSPICIOUS, AlertSeverity.STANDARD,
                InvestigationStatus.UNDER_INVESTIGATION, NOW, NOW);
        when(alertRepository.findByTransactionIdIn(List.of(tx1))).thenReturn(List.of(alert1));

        Map<UUID, AlertSummaryView> result = alertQueryService.findByTransactionIds(List.of(tx1));
        assertThat(result).containsKey(tx1);
        assertThat(result.get(tx1).id()).isEqualTo(alert1.getId());
    }
}
