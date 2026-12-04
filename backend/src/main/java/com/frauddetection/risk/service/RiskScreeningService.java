package com.frauddetection.risk.service;

import com.frauddetection.fraud.domain.CandidateTransaction;
import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.CustomerSnapshot;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleContext;
import com.frauddetection.fraud.domain.RuleMetadata;
import com.frauddetection.fraud.domain.RuleParams;
import com.frauddetection.fraud.domain.RuleResult;
import com.frauddetection.fraud.domain.TransactionHistoryPort;
import com.frauddetection.fraud.service.FraudRuleConfigReader;
import com.frauddetection.fraud.service.FraudRuleEngine;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.RuleEvidenceSnapshot;
import com.frauddetection.risk.domain.ScreeningTransactionStatus;
import com.frauddetection.risk.domain.TriggeredRuleSnapshot;
import com.frauddetection.risk.dto.RiskAssessmentView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Orchestrates fraud rule evaluation, weighted scoring, classification, status mapping, explanation generation,
 * and immutable {@code RiskAssessment} persistence (DESIGN §3.1 steps 4–9, §6.7).
 */
@Service
public class RiskScreeningService {

    private final FraudRuleConfigReader configReader;
    private final FraudRuleEngine fraudRuleEngine;
    private final RiskScoringEngine riskScoringEngine;
    private final RiskClassifier riskClassifier;
    private final TransactionStatusMapper transactionStatusMapper;
    private final ExplanationBuilder explanationBuilder;
    private final TransactionHistoryPort transactionHistoryPort;
    private final RiskAssessmentService riskAssessmentService;

    public RiskScreeningService(
            FraudRuleConfigReader configReader,
            FraudRuleEngine fraudRuleEngine,
            RiskScoringEngine riskScoringEngine,
            RiskClassifier riskClassifier,
            TransactionStatusMapper transactionStatusMapper,
            ExplanationBuilder explanationBuilder,
            TransactionHistoryPort transactionHistoryPort,
            RiskAssessmentService riskAssessmentService) {
        this.configReader = configReader;
        this.fraudRuleEngine = fraudRuleEngine;
        this.riskScoringEngine = riskScoringEngine;
        this.riskClassifier = riskClassifier;
        this.transactionStatusMapper = transactionStatusMapper;
        this.explanationBuilder = explanationBuilder;
        this.transactionHistoryPort = transactionHistoryPort;
        this.riskAssessmentService = riskAssessmentService;
    }

    /**
     * Evaluates a candidate transaction against the current active fraud rule configuration snapshot.
     */
    public ScreeningOutcome screen(ScreeningRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        ConfigSnapshot config = configReader.readSnapshot();

        CandidateTransaction candidate = new CandidateTransaction(
                request.customerId(),
                request.amount(),
                request.merchantName(),
                request.merchantNormalized(),
                request.transactionType(),
                request.location(),
                request.locationNormalized(),
                request.timestamp());
        CustomerSnapshot customer = new CustomerSnapshot(
                request.customerId(),
                request.customerRegisteredLocation(),
                request.customerRegisteredLocationNormalized());
        RuleContext ctx = new RuleContext(candidate, customer, config, transactionHistoryPort, request.timestamp());

        List<RuleResult> results = fraudRuleEngine.evaluate(ctx);
        RiskScoringEngine.ScoreResult scoreResult = riskScoringEngine.score(results, config);
        RiskClassification classification = riskClassifier.classify(scoreResult.riskScore(), config);
        ScreeningTransactionStatus status = transactionStatusMapper.map(classification);
        String explanation = explanationBuilder.build(scoreResult, classification, status);

        List<TriggeredRuleSnapshot> triggeredRules = scoreResult.contributions().stream()
                .map(RiskScreeningService::toTriggeredRuleSnapshot)
                .toList();
        AssessmentConfigSnapshot configSnapshot = toAssessmentConfigSnapshot(config);

        return new ScreeningOutcome(
                scoreResult.riskScore(),
                scoreResult.rawScore(),
                classification,
                status,
                triggeredRules,
                explanation,
                configSnapshot,
                request.timestamp());
    }

    /**
     * Persists the immutable {@code RiskAssessment} for {@code transactionId} inside the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public RiskAssessmentView persistAssessment(UUID transactionId, ScreeningOutcome outcome) {
        Objects.requireNonNull(transactionId, "transactionId must not be null");
        Objects.requireNonNull(outcome, "outcome must not be null");
        return riskAssessmentService.recordAssessment(
                transactionId,
                outcome.riskScore(),
                outcome.rawScore(),
                outcome.classification().name(),
                outcome.triggeredRules(),
                outcome.explanation(),
                outcome.configSnapshot(),
                outcome.assessedAt());
    }

    private static TriggeredRuleSnapshot toTriggeredRuleSnapshot(RiskScoringEngine.RuleContribution contribution) {
        RuleResult result = contribution.result();
        return new TriggeredRuleSnapshot(
                result.code().name(),
                RuleMetadata.ruleName(result.code()),
                contribution.weight(),
                contribution.contribution(),
                result.reason(),
                result.customerSummary(),
                toRuleEvidenceSnapshot(result.evidence()));
    }

    private static RuleEvidenceSnapshot toRuleEvidenceSnapshot(Map<String, Object> evidence) {
        if (evidence == null || evidence.isEmpty()) {
            return null;
        }
        Integer observedCount = asInteger(evidence.get("observedCount"));
        if (observedCount == null) {
            observedCount = asInteger(evidence.get("count"));
        }
        return new RuleEvidenceSnapshot(
                asString(evidence.get("amount")),
                asString(evidence.get("absoluteLimit")),
                asStringList(evidence.get("basis")),
                asString(evidence.get("customerMax")),
                asInteger(evidence.get("historyCount")),
                asInteger(evidence.get("repeatCount")),
                asInteger(evidence.get("windowSeconds")),
                asString(evidence.get("amountTolerancePercent")),
                asString(evidence.get("baselineMedian")),
                asString(evidence.get("deviationMultiplier")),
                asString(evidence.get("fallbackThreshold")),
                asString(evidence.get("location")),
                asStringList(evidence.get("knownLocations")),
                asInteger(evidence.get("lookbackDays")),
                observedCount,
                asInteger(evidence.get("maxTransactions")));
    }

    private static AssessmentConfigSnapshot toAssessmentConfigSnapshot(ConfigSnapshot config) {
        AssessmentConfigSnapshot.RuleSetSnapshot ruleSet = new AssessmentConfigSnapshot.RuleSetSnapshot(
                toRuleConfigSnapshot(RuleCode.HIGH_VALUE, config.rule(RuleCode.HIGH_VALUE)),
                toRuleConfigSnapshot(RuleCode.REPEATED_TXN, config.rule(RuleCode.REPEATED_TXN)),
                toRuleConfigSnapshot(RuleCode.UNUSUAL_SPENDING, config.rule(RuleCode.UNUSUAL_SPENDING)),
                toRuleConfigSnapshot(RuleCode.UNUSUAL_LOCATION, config.rule(RuleCode.UNUSUAL_LOCATION)),
                toRuleConfigSnapshot(RuleCode.HIGH_FREQUENCY, config.rule(RuleCode.HIGH_FREQUENCY)));
        AssessmentConfigSnapshot.ThresholdsSnapshot thresholds = new AssessmentConfigSnapshot.ThresholdsSnapshot(
                config.suspiciousMin(),
                config.highRiskMin());
        return new AssessmentConfigSnapshot(ruleSet, thresholds);
    }

    private static AssessmentConfigSnapshot.RuleConfigSnapshot toRuleConfigSnapshot(
            RuleCode code,
            ConfigSnapshot.RuleConfigEntry entry) {
        AssessmentConfigSnapshot.RuleParamsSnapshot params = switch (code) {
            case HIGH_VALUE -> {
                RuleParams.HighValueParams p = FraudRuleConfigReader.toHighValueParams(entry);
                yield new AssessmentConfigSnapshot.RuleParamsSnapshot(
                        p.absoluteLimit(), p.customerMaxFactor(), p.minHistoryCount(), p.historyWindowDays(),
                        null, null, null, null, null, null, null, null, null);
            }
            case REPEATED_TXN -> {
                RuleParams.RepeatedTxnParams p = FraudRuleConfigReader.toRepeatedTxnParams(entry);
                yield new AssessmentConfigSnapshot.RuleParamsSnapshot(
                        null, null, null, null,
                        p.repeatCount(), p.windowSeconds(), p.amountTolerancePercent(),
                        null, null, null, null, null, null);
            }
            case UNUSUAL_SPENDING -> {
                RuleParams.UnusualSpendingParams p = FraudRuleConfigReader.toUnusualSpendingParams(entry);
                yield new AssessmentConfigSnapshot.RuleParamsSnapshot(
                        null, null, p.minHistoryCount(), null,
                        null, null, null,
                        p.deviationMultiplier(), p.baselineWindowDays(), p.baselineMaxSamples(), p.fallbackThreshold(),
                        null, null);
            }
            case UNUSUAL_LOCATION -> {
                RuleParams.UnusualLocationParams p = FraudRuleConfigReader.toUnusualLocationParams(entry);
                yield new AssessmentConfigSnapshot.RuleParamsSnapshot(
                        null, null, null, null,
                        null, null, null,
                        null, null, null, null,
                        p.lookbackDays(), null);
            }
            case HIGH_FREQUENCY -> {
                RuleParams.HighFrequencyParams p = FraudRuleConfigReader.toHighFrequencyParams(entry);
                yield new AssessmentConfigSnapshot.RuleParamsSnapshot(
                        null, null, null, null,
                        null, p.windowSeconds(), null,
                        null, null, null, null,
                        null, p.maxTransactions());
            }
        };
        return new AssessmentConfigSnapshot.RuleConfigSnapshot(entry.enabled(), entry.weight(), params);
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Integer asInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }

    private static List<String> asStringList(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of(String.valueOf(value));
    }

    public record ScreeningRequest(
            UUID customerId,
            String customerRegisteredLocation,
            String customerRegisteredLocationNormalized,
            BigDecimal amount,
            String merchantName,
            String merchantNormalized,
            String transactionType,
            String location,
            String locationNormalized,
            Instant timestamp
    ) {
    }

    public record ScreeningOutcome(
            int riskScore,
            int rawScore,
            RiskClassification classification,
            ScreeningTransactionStatus status,
            List<TriggeredRuleSnapshot> triggeredRules,
            String explanation,
            AssessmentConfigSnapshot configSnapshot,
            Instant assessedAt
    ) {
        public ScreeningOutcome {
            triggeredRules = triggeredRules == null ? List.of() : List.copyOf(triggeredRules);
        }
    }
}
