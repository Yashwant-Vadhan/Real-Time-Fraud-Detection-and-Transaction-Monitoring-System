package com.frauddetection.simulation.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.config.LocationsProperties;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.common.util.TextNormalizer;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.HistoryEntry;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleParams;
import com.frauddetection.fraud.domain.TransactionHistoryPort;
import com.frauddetection.fraud.service.FraudRuleConfigReader;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.simulation.dto.FraudScenarioCode;
import com.frauddetection.simulation.dto.FraudScenarioDescriptor;
import com.frauddetection.simulation.dto.FraudScenarioRunResponse;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.dto.TransactionResponse;
import com.frauddetection.transaction.service.TransactionProcessingService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Generates and runs the 8 deterministic fraud demonstration scenarios defined in DESIGN §7.5.
 * Every scenario transaction uses {@link TransactionSource#FRAUD_SCENARIO} and flows through
 * {@link TransactionProcessingService} with no rule-engine bypass.
 */
@Service
public class FraudScenarioService {

    private static final BigDecimal MULTIPLIER_1_2 = new BigDecimal("1.2");
    private static final BigDecimal TWO = new BigDecimal("2");
    private static final BigDecimal ONE_PAISA = new BigDecimal("0.01");
    private static final BigDecimal MAX_TXN_AMOUNT = new BigDecimal("10000000.00");
    private static final BigDecimal REPEATED_AMOUNT = new BigDecimal("499.00");
    private static final BigDecimal UNUSUAL_LOCATION_AMOUNT = new BigDecimal("300.00");

    private static final List<String> DISTINCT_MERCHANTS = List.of(
            "Grocery Mart",
            "Metro Fuel Station",
            "Quick Bites Cafe",
            "City Cab Services",
            "Online Bazaar",
            "Pharmacy Plus",
            "Electro World",
            "Book Haven",
            "Fashion Street",
            "Movie Palace",
            "Mobile Recharge Hub",
            "Utility Bill Pay");

    private static final List<BigDecimal> SEED_AMOUNTS = List.of(
            new BigDecimal("200.00"),
            new BigDecimal("350.00"),
            new BigDecimal("500.00"),
            new BigDecimal("650.00"),
            new BigDecimal("800.00"),
            new BigDecimal("250.00"),
            new BigDecimal("400.00"),
            new BigDecimal("550.00"),
            new BigDecimal("700.00"),
            new BigDecimal("750.00"),
            new BigDecimal("300.00"));

    private final SimulationProperties properties;
    private final SimulationCapService capService;
    private final FraudRuleConfigReader configReader;
    private final TransactionHistoryPort historyPort;
    private final TransactionProcessingService processingService;
    private final CustomerQueryService customerQueryService;
    private final UserQueryService userQueryService;
    private final LocationsProperties locationsProperties;
    private final AuditService auditService;
    private final Clock clock;

    public FraudScenarioService(
            SimulationProperties properties,
            SimulationCapService capService,
            FraudRuleConfigReader configReader,
            TransactionHistoryPort historyPort,
            TransactionProcessingService processingService,
            CustomerQueryService customerQueryService,
            UserQueryService userQueryService,
            LocationsProperties locationsProperties,
            AuditService auditService,
            Clock clock) {
        this.properties = properties;
        this.capService = capService;
        this.configReader = configReader;
        this.historyPort = historyPort;
        this.processingService = processingService;
        this.customerQueryService = customerQueryService;
        this.userQueryService = userQueryService;
        this.locationsProperties = locationsProperties;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * Lists all 8 fraud demonstration scenarios (DESIGN §10.4 C15).
     */
    public List<FraudScenarioDescriptor> listScenarios() {
        return Arrays.stream(FraudScenarioCode.values())
                .map(FraudScenarioCode::toDescriptor)
                .toList();
    }

    /**
     * Executes the requested fraud scenario for {@code customerId} against current rule configuration (DESIGN §7.5, C16).
     */
    public FraudScenarioRunResponse runScenario(UUID customerId, String rawScenarioCode) {
        FraudScenarioCode scenario = FraudScenarioCode.fromCode(rawScenarioCode);
        CustomerQueryService.CustomerSummaryView customer = customerQueryService.findSummaryByCustomerId(customerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer profile not found."));
        UserQueryService.UserSummaryView user = userQueryService.findById(customer.userId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User account not found."));

        ConfigSnapshot config = configReader.readSnapshot();
        Instant now = clock.instant();
        String familiarLocation = customer.registeredLocation().trim();

        ScenarioExecution execution = switch (scenario) {
            case HIGH_VALUE -> runHighValue(customerId, familiarLocation, config);
            case REPEATED -> runRepeated(customerId, familiarLocation, config);
            case UNUSUAL_SPENDING -> runUnusualSpending(customerId, familiarLocation, config, now);
            case UNUSUAL_LOCATION -> runUnusualLocation(customerId, familiarLocation, config, now);
            case HIGH_FREQUENCY -> runHighFrequency(customerId, familiarLocation, config);
            case COMBO_VALUE_LOCATION -> runComboValueLocation(customerId, familiarLocation, config, now);
            case COMBO_REPEAT_FREQUENCY -> runComboRepeatFrequency(customerId, familiarLocation, config);
            case COMBO_ALL -> runComboAll(customerId, familiarLocation, config, now);
        };

        List<TransactionResponse> txResponses = execution.details().stream()
                .map(TransactionResponse::fromDetail)
                .toList();

        List<String> expectedRules = scenario.expectedRuleNames();
        List<String> triggeredRules = collectTriggeredRules(execution.details());
        boolean expectedRulesTriggered = triggeredRules.containsAll(expectedRules);
        String notes = buildNotes(scenario, expectedRules, triggeredRules, expectedRulesTriggered, config, execution.notePrefix());

        auditService.record(
                AuditAction.SCENARIO_RUN,
                customer.userId(),
                user.email(),
                user.role(),
                "CUSTOMER",
                customerId.toString(),
                Map.of(
                        "scenarioCode", scenario.name(),
                        "transactions", txResponses.size(),
                        "expectedRulesTriggered", expectedRulesTriggered));

        return new FraudScenarioRunResponse(
                scenario.name(),
                txResponses,
                expectedRules,
                triggeredRules,
                expectedRulesTriggered,
                notes);
    }

    private ScenarioExecution runHighValue(UUID customerId, String familiarLocation, ConfigSnapshot config) {
        guardCountAndCap(customerId, 1);
        RuleParams.HighValueParams hv = FraudRuleConfigReader.toHighValueParams(config.rule(RuleCode.HIGH_VALUE));
        BigDecimal amount = scaleAndCap(hv.absoluteLimit().multiply(MULTIPLIER_1_2));
        TransactionDetailResponse detail = process(customerId, amount, "Jewel Palace", TransactionType.CARD, familiarLocation);
        return new ScenarioExecution(List.of(detail), null);
    }

    private ScenarioExecution runRepeated(UUID customerId, String familiarLocation, ConfigSnapshot config) {
        RuleParams.RepeatedTxnParams rep = FraudRuleConfigReader.toRepeatedTxnParams(config.rule(RuleCode.REPEATED_TXN));
        int count = rep.repeatCount();
        guardCountAndCap(customerId, count);

        List<TransactionDetailResponse> details = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            details.add(process(customerId, REPEATED_AMOUNT, "Quick Bites Cafe", TransactionType.UPI, familiarLocation));
        }
        return new ScenarioExecution(details, null);
    }

    private ScenarioExecution runUnusualSpending(
            UUID customerId,
            String familiarLocation,
            ConfigSnapshot config,
            Instant now) {
        RuleParams.UnusualSpendingParams us =
                FraudRuleConfigReader.toUnusualSpendingParams(config.rule(RuleCode.UNUSUAL_SPENDING));
        RuleParams.HighValueParams hv =
                FraudRuleConfigReader.toHighValueParams(config.rule(RuleCode.HIGH_VALUE));
        ConfigSnapshot.RuleConfigEntry hfEntry = config.rule(RuleCode.HIGH_FREQUENCY);
        RuleParams.HighFrequencyParams hf = FraudRuleConfigReader.toHighFrequencyParams(hfEntry);

        Instant baselineSince = now.minus(us.baselineWindowDays(), ChronoUnit.DAYS);
        List<BigDecimal> existingApproved = historyPort.approvedAmounts(
                customerId, baselineSince, us.baselineMaxSamples());
        int seedCount = Math.max(0, us.minHistoryCount() - existingApproved.size());
        int totalCount = seedCount + 1;

        guardCountAndCap(customerId, totalCount);

        if (seedCount > 0 && hfEntry.enabled()) {
            Instant freqSince = now.minusSeconds(hf.windowSeconds());
            List<HistoryEntry> recentEntries = historyPort.entriesSince(customerId, freqSince);
            int priorFreqCount = recentEntries.size();
            if (priorFreqCount + seedCount > hf.maxTransactions()) {
                if (seedCount > hf.maxTransactions()) {
                    throw new ApiException(
                            ErrorCode.SCENARIO_NOT_READY,
                            "Seeding " + seedCount + " baseline transactions exceeds the current high-frequency limit ("
                                    + hf.maxTransactions() + " in " + hf.windowSeconds() + "s).");
                }
                long secondsToWait = computeSecondsToWait(
                        recentEntries, priorFreqCount + seedCount - hf.maxTransactions(), hf.windowSeconds(), now);
                throw new ApiException(
                        ErrorCode.SCENARIO_NOT_READY,
                        "Recent activity in the frequency window would push seed transactions over the limit; "
                                + "please wait " + secondsToWait + " seconds and retry.");
            }
        }

        List<TransactionDetailResponse> details = new ArrayList<>(totalCount);
        for (int i = 0; i < seedCount; i++) {
            String merchant = merchantForIndex(i);
            BigDecimal seedAmount = SEED_AMOUNTS.get(i % SEED_AMOUNTS.size());
            TransactionType type = (i % 2 == 0) ? TransactionType.UPI : TransactionType.CARD;
            details.add(process(customerId, seedAmount, merchant, type, familiarLocation));
        }

        List<BigDecimal> updatedApproved = historyPort.approvedAmounts(
                customerId, baselineSince, us.baselineMaxSamples());
        BigDecimal spikeAmount = computeUnusualSpendingAmount(updatedApproved, us, hv);
        details.add(process(customerId, spikeAmount, "Electro World", TransactionType.CARD, familiarLocation));

        String notePrefix = seedCount > 0
                ? "Seeded " + seedCount + " baseline transaction(s) before submitting the spending spike."
                : null;
        return new ScenarioExecution(details, notePrefix);
    }

    private ScenarioExecution runUnusualLocation(
            UUID customerId,
            String familiarLocation,
            ConfigSnapshot config,
            Instant now) {
        guardCountAndCap(customerId, 1);
        String unknownLocation = resolveUnknownLocation(customerId, familiarLocation, config, now);
        TransactionDetailResponse detail = process(
                customerId, UNUSUAL_LOCATION_AMOUNT, "Travel Express", TransactionType.CARD, unknownLocation);
        return new ScenarioExecution(List.of(detail), null);
    }

    private ScenarioExecution runHighFrequency(UUID customerId, String familiarLocation, ConfigSnapshot config) {
        RuleParams.HighFrequencyParams hf = FraudRuleConfigReader.toHighFrequencyParams(config.rule(RuleCode.HIGH_FREQUENCY));
        int count = hf.maxTransactions() + 1;
        guardCountAndCap(customerId, count);

        List<TransactionDetailResponse> details = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String merchant = merchantForIndex(i);
            BigDecimal amount = BigDecimal.valueOf(150L + (i * 70L)).setScale(2, RoundingMode.HALF_UP);
            TransactionType type = (i % 2 == 0) ? TransactionType.UPI : TransactionType.CARD;
            details.add(process(customerId, amount, merchant, type, familiarLocation));
        }
        return new ScenarioExecution(details, null);
    }

    private ScenarioExecution runComboValueLocation(
            UUID customerId,
            String familiarLocation,
            ConfigSnapshot config,
            Instant now) {
        guardCountAndCap(customerId, 1);
        RuleParams.HighValueParams hv = FraudRuleConfigReader.toHighValueParams(config.rule(RuleCode.HIGH_VALUE));
        String unknownLocation = resolveUnknownLocation(customerId, familiarLocation, config, now);
        BigDecimal amount = scaleAndCap(hv.absoluteLimit().multiply(MULTIPLIER_1_2));
        TransactionDetailResponse detail = process(customerId, amount, "Jewel Palace", TransactionType.CARD, unknownLocation);
        return new ScenarioExecution(List.of(detail), null);
    }

    private ScenarioExecution runComboRepeatFrequency(UUID customerId, String familiarLocation, ConfigSnapshot config) {
        RuleParams.RepeatedTxnParams rep = FraudRuleConfigReader.toRepeatedTxnParams(config.rule(RuleCode.REPEATED_TXN));
        RuleParams.HighFrequencyParams hf = FraudRuleConfigReader.toHighFrequencyParams(config.rule(RuleCode.HIGH_FREQUENCY));
        int count = Math.max(rep.repeatCount(), hf.maxTransactions() + 1);
        guardCountAndCap(customerId, count);

        List<TransactionDetailResponse> details = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            details.add(process(customerId, REPEATED_AMOUNT, "Online Bazaar", TransactionType.UPI, familiarLocation));
        }
        return new ScenarioExecution(details, null);
    }

    private ScenarioExecution runComboAll(
            UUID customerId,
            String familiarLocation,
            ConfigSnapshot config,
            Instant now) {
        RuleParams.HighValueParams hv = FraudRuleConfigReader.toHighValueParams(config.rule(RuleCode.HIGH_VALUE));
        RuleParams.RepeatedTxnParams rep = FraudRuleConfigReader.toRepeatedTxnParams(config.rule(RuleCode.REPEATED_TXN));
        RuleParams.UnusualSpendingParams us =
                FraudRuleConfigReader.toUnusualSpendingParams(config.rule(RuleCode.UNUSUAL_SPENDING));
        RuleParams.HighFrequencyParams hf = FraudRuleConfigReader.toHighFrequencyParams(config.rule(RuleCode.HIGH_FREQUENCY));

        int count = Math.max(rep.repeatCount(), hf.maxTransactions() + 1);
        guardCountAndCap(customerId, count);
        String unknownLocation = resolveUnknownLocation(customerId, familiarLocation, config, now);

        BigDecimal amount = hv.absoluteLimit().multiply(MULTIPLIER_1_2);
        BigDecimal fallbackTarget = us.fallbackThreshold().multiply(MULTIPLIER_1_2);
        if (fallbackTarget.compareTo(amount) > 0) {
            amount = fallbackTarget;
        }
        Instant baselineSince = now.minus(us.baselineWindowDays(), ChronoUnit.DAYS);
        List<BigDecimal> approved = historyPort.approvedAmounts(customerId, baselineSince, us.baselineMaxSamples());
        if (approved.size() >= us.minHistoryCount()) {
            BigDecimal medianTarget = computeMedian(approved)
                    .multiply(us.deviationMultiplier())
                    .multiply(MULTIPLIER_1_2);
            if (medianTarget.compareTo(amount) > 0) {
                amount = medianTarget;
            }
        }
        amount = scaleAndCap(amount);

        List<TransactionDetailResponse> details = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            details.add(process(customerId, amount, "Jewel Palace", TransactionType.CARD, unknownLocation));
        }
        return new ScenarioExecution(details, null);
    }

    private void guardCountAndCap(UUID customerId, int plannedCount) {
        if (plannedCount > properties.getMaxScenarioTransactions()) {
            throw new ApiException(
                    ErrorCode.SCENARIO_NOT_READY,
                    "Scenario requires " + plannedCount + " transactions, exceeding the maximum of "
                            + properties.getMaxScenarioTransactions() + " per scenario run.");
        }
        capService.ensureCapacityAvailable(customerId, plannedCount);
    }

    private String resolveUnknownLocation(
            UUID customerId,
            String familiarLocation,
            ConfigSnapshot config,
            Instant now) {
        RuleParams.UnusualLocationParams locParams =
                FraudRuleConfigReader.toUnusualLocationParams(config.rule(RuleCode.UNUSUAL_LOCATION));
        Instant since = now.minus(locParams.lookbackDays(), ChronoUnit.DAYS);

        Set<String> known = new LinkedHashSet<>();
        known.add(TextNormalizer.normalize(familiarLocation));
        known.addAll(historyPort.approvedLocations(customerId, since));

        for (String candidate : locationsProperties.getAllowed()) {
            if (!known.contains(TextNormalizer.normalize(candidate))) {
                return candidate;
            }
        }
        long lookbackSeconds = (long) locParams.lookbackDays() * 86_400L;
        throw new ApiException(
                ErrorCode.SCENARIO_NOT_READY,
                "All allowed locations are already in your known locations within the " + locParams.lookbackDays()
                        + "-day lookback window; wait up to " + lookbackSeconds
                        + " seconds for an older location to expire.");
    }

    private TransactionDetailResponse process(
            UUID customerId,
            BigDecimal amount,
            String merchantName,
            TransactionType type,
            String location) {
        return processingService.process(new ProcessTransactionCommand(
                customerId,
                amount,
                merchantName,
                type,
                location,
                TransactionSource.FRAUD_SCENARIO));
    }

    private static BigDecimal computeUnusualSpendingAmount(
            List<BigDecimal> approvedAmounts,
            RuleParams.UnusualSpendingParams us,
            RuleParams.HighValueParams hv) {
        BigDecimal threshold;
        if (approvedAmounts.size() >= us.minHistoryCount()) {
            BigDecimal median = computeMedian(approvedAmounts);
            threshold = median.multiply(us.deviationMultiplier());
        } else {
            threshold = us.fallbackThreshold();
        }
        BigDecimal target = scaleAndCap(threshold.multiply(MULTIPLIER_1_2));
        BigDecimal belowAbsolute = hv.absoluteLimit().subtract(ONE_PAISA).setScale(2, RoundingMode.HALF_UP);
        if (target.compareTo(hv.absoluteLimit()) >= 0 && belowAbsolute.compareTo(threshold) > 0) {
            return belowAbsolute;
        }
        return target;
    }

    private static BigDecimal computeMedian(List<BigDecimal> values) {
        List<BigDecimal> sorted = new ArrayList<>(values);
        sorted.sort(Comparator.naturalOrder());
        int size = sorted.size();
        if (size % 2 == 1) {
            return sorted.get(size / 2).setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal low = sorted.get((size / 2) - 1);
        BigDecimal high = sorted.get(size / 2);
        return low.add(high).divide(TWO, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scaleAndCap(BigDecimal value) {
        BigDecimal scaled = value.setScale(2, RoundingMode.HALF_UP);
        if (scaled.compareTo(MAX_TXN_AMOUNT) > 0) {
            return MAX_TXN_AMOUNT;
        }
        if (scaled.compareTo(ONE_PAISA) < 0) {
            return ONE_PAISA;
        }
        return scaled;
    }

    private static long computeSecondsToWait(
            List<HistoryEntry> recentEntries,
            int entriesToExpire,
            int windowSeconds,
            Instant now) {
        if (recentEntries.isEmpty() || entriesToExpire <= 0) {
            return windowSeconds;
        }
        List<Instant> sortedAsc = recentEntries.stream()
                .map(HistoryEntry::timestamp)
                .sorted()
                .toList();
        int idx = Math.min(entriesToExpire - 1, sortedAsc.size() - 1);
        Instant expiresAt = sortedAsc.get(idx).plusSeconds(windowSeconds);
        long remaining = Duration.between(now, expiresAt).getSeconds() + 1;
        return Math.max(1L, remaining);
    }

    private static String merchantForIndex(int index) {
        if (index < DISTINCT_MERCHANTS.size()) {
            return DISTINCT_MERCHANTS.get(index);
        }
        return DISTINCT_MERCHANTS.get(index % DISTINCT_MERCHANTS.size()) + " #" + (index + 1);
    }

    private static List<String> collectTriggeredRules(List<TransactionDetailResponse> details) {
        EnumSet<RuleCode> union = EnumSet.noneOf(RuleCode.class);
        for (TransactionDetailResponse detail : details) {
            RiskAssessmentView assessment = detail.riskAssessment();
            if (assessment == null) {
                continue;
            }
            for (RiskAssessmentView.TriggeredRuleView rule : assessment.triggeredRules()) {
                try {
                    union.add(RuleCode.valueOf(rule.ruleCode()));
                } catch (IllegalArgumentException ignored) {
                    // Ignore non-standard codes if any ever appear
                }
            }
        }
        return union.stream().map(RuleCode::name).toList();
    }

    private static String buildNotes(
            FraudScenarioCode scenario,
            List<String> expectedRules,
            List<String> triggeredRules,
            boolean expectedRulesTriggered,
            ConfigSnapshot config,
            String notePrefix) {
        List<String> parts = new ArrayList<>();
        if (notePrefix != null && !notePrefix.isBlank()) {
            parts.add(notePrefix);
        }
        if (expectedRulesTriggered) {
            parts.add("All expected rules triggered for scenario " + scenario.name() + ".");
        } else {
            List<String> missing = expectedRules.stream()
                    .filter(r -> !triggeredRules.contains(r))
                    .toList();
            List<String> disabled = missing.stream()
                    .filter(r -> !config.rule(RuleCode.valueOf(r)).enabled())
                    .toList();
            if (!disabled.isEmpty()) {
                parts.add("Expected rule(s) did not trigger because they are currently disabled: "
                        + String.join(", ", disabled) + ".");
            } else {
                parts.add("Expected rule(s) did not trigger under the current configuration: "
                        + String.join(", ", missing) + ".");
            }
        }
        return String.join(" ", parts);
    }

    private record ScenarioExecution(List<TransactionDetailResponse> details, String notePrefix) {
    }
}
