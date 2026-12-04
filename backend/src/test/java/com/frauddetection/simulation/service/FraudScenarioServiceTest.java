package com.frauddetection.simulation.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.config.LocationsProperties;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.HistoryEntry;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.TransactionHistoryPort;
import com.frauddetection.fraud.service.FraudRuleConfigReader;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.simulation.dto.FraudScenarioDescriptor;
import com.frauddetection.simulation.dto.FraudScenarioRunResponse;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.service.TransactionProcessingService;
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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FraudScenarioServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

    @Mock
    private SimulationCapService capService;

    @Mock
    private FraudRuleConfigReader configReader;

    @Mock
    private TransactionHistoryPort historyPort;

    @Mock
    private TransactionProcessingService processingService;

    @Mock
    private CustomerQueryService customerQueryService;

    @Mock
    private UserQueryService userQueryService;

    @Mock
    private AuditService auditService;

    private SimulationProperties properties;
    private LocationsProperties locationsProperties;
    private FraudScenarioService service;

    @BeforeEach
    void setUp() {
        properties = new SimulationProperties();
        locationsProperties = new LocationsProperties();
        locationsProperties.setAllowed(List.of("Chennai", "Mumbai", "Delhi"));
        service = new FraudScenarioService(
                properties,
                capService,
                configReader,
                historyPort,
                processingService,
                customerQueryService,
                userQueryService,
                locationsProperties,
                auditService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void listScenariosReturnsAllEightInDesignOrder() {
        List<FraudScenarioDescriptor> list = service.listScenarios();
        assertThat(list).extracting(FraudScenarioDescriptor::code).containsExactly(
                "HIGH_VALUE",
                "REPEATED",
                "UNUSUAL_SPENDING",
                "UNUSUAL_LOCATION",
                "HIGH_FREQUENCY",
                "COMBO_VALUE_LOCATION",
                "COMBO_REPEAT_FREQUENCY",
                "COMBO_ALL");
    }

    @Test
    void unknownScenarioCodeThrowsNotFound() {
        assertThatThrownBy(() -> service.runScenario(UUID.randomUUID(), "NO_SUCH_SCENARIO"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void highValueScenarioDerivesAmountFromCurrentConfigAndAuditsRun() {
        UUID customerId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        stubCustomer(customerId, userId, "Chennai");
        ConfigSnapshot config = configWithHighValueLimit(new BigDecimal("100000.00"), true);
        when(configReader.readSnapshot()).thenReturn(config);
        when(processingService.process(any())).thenReturn(detail(
                customerId,
                new BigDecimal("120000.00"),
                TransactionStatus.FLAGGED,
                50,
                RiskClassification.SUSPICIOUS,
                List.of("HIGH_VALUE", "UNUSUAL_SPENDING")));

        FraudScenarioRunResponse response = service.runScenario(customerId, "HIGH_VALUE");

        ArgumentCaptor<ProcessTransactionCommand> cmdCaptor = ArgumentCaptor.forClass(ProcessTransactionCommand.class);
        verify(processingService).process(cmdCaptor.capture());
        assertThat(cmdCaptor.getValue().amount()).isEqualByComparingTo("120000.00");
        assertThat(cmdCaptor.getValue().source()).isEqualTo(TransactionSource.FRAUD_SCENARIO);
        assertThat(cmdCaptor.getValue().location()).isEqualTo("Chennai");

        assertThat(response.scenarioCode()).isEqualTo("HIGH_VALUE");
        assertThat(response.expectedRules()).containsExactly("HIGH_VALUE");
        assertThat(response.triggeredRules()).containsExactly("HIGH_VALUE", "UNUSUAL_SPENDING");
        assertThat(response.expectedRulesTriggered()).isTrue();
        assertThat(response.transactions()).hasSize(1);

        verify(auditService).record(
                eq(AuditAction.SCENARIO_RUN),
                eq(userId),
                eq("cust@example.test"),
                eq("CUSTOMER"),
                eq("CUSTOMER"),
                eq(customerId.toString()),
                any());
    }

    @Test
    void disabledRuleReportsExpectedRulesTriggeredFalseWithClearNotes() {
        UUID customerId = UUID.randomUUID();
        stubCustomer(customerId, UUID.randomUUID(), "Chennai");
        when(configReader.readSnapshot()).thenReturn(configWithHighValueLimit(new BigDecimal("50000.00"), false));
        when(processingService.process(any())).thenReturn(detail(
                customerId,
                new BigDecimal("60000.00"),
                TransactionStatus.APPROVED,
                20,
                RiskClassification.NORMAL,
                List.of("UNUSUAL_SPENDING")));

        FraudScenarioRunResponse response = service.runScenario(customerId, "HIGH_VALUE");

        assertThat(response.expectedRulesTriggered()).isFalse();
        assertThat(response.triggeredRules()).containsExactly("UNUSUAL_SPENDING");
        assertThat(response.notes()).contains("disabled").contains("HIGH_VALUE");
    }

    @Test
    void unusualSpendingThrowsScenarioNotReadyWithSecondsToWaitWhenFrequencyWindowCollides() {
        UUID customerId = UUID.randomUUID();
        stubCustomer(customerId, UUID.randomUUID(), "Chennai");
        when(configReader.readSnapshot()).thenReturn(configWithHighValueLimit(new BigDecimal("50000.00"), true));
        when(historyPort.approvedAmounts(eq(customerId), any(), anyInt())).thenReturn(List.of());
        when(historyPort.entriesSince(eq(customerId), any())).thenReturn(List.of(
                new HistoryEntry(new BigDecimal("100.00"), "cafe", NOW.minusSeconds(120)),
                new HistoryEntry(new BigDecimal("200.00"), "mart", NOW.minusSeconds(60))));

        assertThatThrownBy(() -> service.runScenario(customerId, "UNUSUAL_SPENDING"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getErrorCode()).isEqualTo(ErrorCode.SCENARIO_NOT_READY);
                    // 2 prior + 5 seeds = 7 > 5 -> need 2 oldest entries to expire; 2nd oldest expires at NOW - 60 + 600 = NOW + 540 (+1 = 541s)
                    assertThat(apiEx.getMessage()).contains("541 seconds");
                });
        verify(processingService, never()).process(any());
    }

    @Test
    void exceedsMaxScenarioTransactionsThrowsScenarioNotReady() {
        properties.setMaxScenarioTransactions(4);
        UUID customerId = UUID.randomUUID();
        stubCustomer(customerId, UUID.randomUUID(), "Chennai");
        when(configReader.readSnapshot()).thenReturn(configWithHighValueLimit(new BigDecimal("50000.00"), true));

        assertThatThrownBy(() -> service.runScenario(customerId, "HIGH_FREQUENCY"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SCENARIO_NOT_READY);
        verify(processingService, never()).process(any());
    }

    @Test
    void allLocationsAlreadyKnownThrowsScenarioNotReady() {
        UUID customerId = UUID.randomUUID();
        stubCustomer(customerId, UUID.randomUUID(), "Chennai");
        when(configReader.readSnapshot()).thenReturn(configWithHighValueLimit(new BigDecimal("50000.00"), true));
        when(historyPort.approvedLocations(eq(customerId), any())).thenReturn(Set.of("mumbai", "delhi"));

        assertThatThrownBy(() -> service.runScenario(customerId, "UNUSUAL_LOCATION"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SCENARIO_NOT_READY);
        verify(processingService, never()).process(any());
    }

    @Test
    void simulationCapReachedBlocksBeforeProcessingAnyTransaction() {
        UUID customerId = UUID.randomUUID();
        stubCustomer(customerId, UUID.randomUUID(), "Chennai");
        when(configReader.readSnapshot()).thenReturn(configWithHighValueLimit(new BigDecimal("50000.00"), true));
        doThrow(new ApiException(ErrorCode.SIMULATION_CAP_REACHED, "Cap reached."))
                .when(capService).ensureCapacityAvailable(customerId, 1);

        assertThatThrownBy(() -> service.runScenario(customerId, "HIGH_VALUE"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SIMULATION_CAP_REACHED);
        verify(processingService, never()).process(any());
    }

    private void stubCustomer(UUID customerId, UUID userId, String location) {
        when(customerQueryService.findSummaryByCustomerId(customerId))
                .thenReturn(Optional.of(new CustomerQueryService.CustomerSummaryView(customerId, userId, location)));
        when(userQueryService.findById(userId))
                .thenReturn(Optional.of(new UserQueryService.UserSummaryView(
                        userId, "Customer", "cust@example.test", "CUSTOMER", true)));
    }

    private static TransactionDetailResponse detail(
            UUID customerId,
            BigDecimal amount,
            TransactionStatus status,
            int score,
            RiskClassification classification,
            List<String> triggeredCodes) {
        List<RiskAssessmentView.TriggeredRuleView> rules = triggeredCodes.stream()
                .map(c -> RiskAssessmentView.TriggeredRuleView.forCustomer(c, c, "summary"))
                .toList();
        return new TransactionDetailResponse(
                UUID.randomUUID(),
                customerId,
                null,
                amount,
                "INR",
                "Merchant",
                TransactionType.CARD,
                "Chennai",
                NOW,
                status,
                score,
                classification,
                TransactionSource.FRAUD_SCENARIO,
                RiskAssessmentView.forCustomer(score, classification.name(), rules, NOW),
                null);
    }

    private static ConfigSnapshot configWithHighValueLimit(BigDecimal absoluteLimit, boolean highValueEnabled) {
        Map<RuleCode, ConfigSnapshot.RuleConfigEntry> rules = new EnumMap<>(RuleCode.class);
        rules.put(RuleCode.HIGH_VALUE, new ConfigSnapshot.RuleConfigEntry(
                RuleCode.HIGH_VALUE, highValueEnabled, 30, Map.of(
                        "absoluteLimit", absoluteLimit,
                        "customerMaxFactor", new BigDecimal("3.0"),
                        "minHistoryCount", 3,
                        "historyWindowDays", 90)));
        rules.put(RuleCode.REPEATED_TXN, new ConfigSnapshot.RuleConfigEntry(
                RuleCode.REPEATED_TXN, true, 25, Map.of(
                        "repeatCount", 3,
                        "windowSeconds", 300,
                        "amountTolerancePercent", new BigDecimal("5"))));
        rules.put(RuleCode.UNUSUAL_SPENDING, new ConfigSnapshot.RuleConfigEntry(
                RuleCode.UNUSUAL_SPENDING, true, 20, Map.of(
                        "deviationMultiplier", new BigDecimal("3.0"),
                        "minHistoryCount", 5,
                        "baselineWindowDays", 90,
                        "baselineMaxSamples", 100,
                        "fallbackThreshold", new BigDecimal("25000.00"))));
        rules.put(RuleCode.UNUSUAL_LOCATION, new ConfigSnapshot.RuleConfigEntry(
                RuleCode.UNUSUAL_LOCATION, true, 15, Map.of("lookbackDays", 90)));
        rules.put(RuleCode.HIGH_FREQUENCY, new ConfigSnapshot.RuleConfigEntry(
                RuleCode.HIGH_FREQUENCY, true, 10, Map.of(
                        "maxTransactions", 5,
                        "windowSeconds", 600)));
        return new ConfigSnapshot(rules, 30, 60);
    }
}
