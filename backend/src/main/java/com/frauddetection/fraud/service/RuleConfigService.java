package com.frauddetection.fraud.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.fraud.domain.FraudRuleConfiguration;
import com.frauddetection.fraud.domain.RiskClassificationConfig;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleMetadata;
import com.frauddetection.fraud.dto.ClassificationThresholdsView;
import com.frauddetection.fraud.dto.RuleConfigView;
import com.frauddetection.fraud.dto.RulesOverviewResponse;
import com.frauddetection.fraud.dto.UpdateRuleRequest;
import com.frauddetection.fraud.dto.UpdateRuleResponse;
import com.frauddetection.fraud.dto.UpdateThresholdsRequest;
import com.frauddetection.fraud.repository.FraudRuleConfigurationRepository;
import com.frauddetection.fraud.repository.RiskClassificationConfigRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Admin service for reading and updating fraud rule configurations and classification thresholds (DESIGN §10.5).
 */
@Service
public class RuleConfigService {

    private static final Map<RuleCode, String> RULE_DESCRIPTIONS = Map.of(
            RuleCode.HIGH_VALUE, "Triggers when amount exceeds absolute limit or customer historical max factor.",
            RuleCode.REPEATED_TXN, "Triggers on repeated similar-amount payments to the same merchant in a short window.",
            RuleCode.UNUSUAL_SPENDING, "Triggers when amount deviates above customer baseline median or fallback threshold.",
            RuleCode.UNUSUAL_LOCATION, "Triggers when transaction location is outside registered and approved locations.",
            RuleCode.HIGH_FREQUENCY, "Triggers when transaction velocity exceeds the configured window limit."
    );

    private final FraudRuleConfigurationRepository ruleRepository;
    private final RiskClassificationConfigRepository classificationRepository;
    private final RuleConfigValidator validator;
    private final AuditService auditService;
    private final Clock clock;

    public RuleConfigService(
            FraudRuleConfigurationRepository ruleRepository,
            RiskClassificationConfigRepository classificationRepository,
            RuleConfigValidator validator,
            AuditService auditService,
            Clock clock) {
        this.ruleRepository = ruleRepository;
        this.classificationRepository = classificationRepository;
        this.validator = validator;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * Returns all 5 rule configurations, current classification thresholds, enabled weight sum, and warnings.
     */
    @Transactional(readOnly = true)
    public RulesOverviewResponse getOverview() {
        List<FraudRuleConfiguration> configs = sortedRules();
        List<RuleConfigView> ruleViews = configs.stream().map(RuleConfigService::toView).toList();
        RiskClassificationConfig thresholds = loadThresholds();
        int weightSum = enabledWeightSum(configs);
        return new RulesOverviewResponse(
                ruleViews,
                toThresholdsView(thresholds),
                weightSum,
                warningsForWeightSum(weightSum));
    }

    /**
     * Validates and updates a single rule configuration with optimistic locking and audit logging.
     */
    @Transactional
    public UpdateRuleResponse updateRule(
            RuleCode ruleCode,
            UpdateRuleRequest request,
            UUID actorUserId,
            String actorEmail) {
        validator.validateRuleUpdate(ruleCode, request.enabled(), request.weight(), request.params());

        FraudRuleConfiguration config = ruleRepository.findById(ruleCode)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Rule configuration not found."));
        if (config.getVersion() != request.version()) {
            throw new ApiException(
                    ErrorCode.CONFIG_VERSION_CONFLICT,
                    "Rule configuration was modified concurrently; reload and retry.");
        }

        Map<String, Object> before = Map.of(
                "enabled", config.isEnabled(),
                "weight", (int) config.getWeight(),
                "params", config.getParams(),
                "version", config.getVersion());

        config.update(
                request.enabled(),
                request.weight().shortValue(),
                request.params(),
                actorUserId,
                clock.instant());
        FraudRuleConfiguration saved = ruleRepository.saveAndFlush(config);

        Map<String, Object> after = Map.of(
                "enabled", saved.isEnabled(),
                "weight", (int) saved.getWeight(),
                "params", saved.getParams(),
                "version", saved.getVersion());

        auditService.record(
                AuditAction.RULE_CONFIG_UPDATED,
                actorUserId,
                actorEmail,
                "ADMIN",
                "RULE",
                ruleCode.name(),
                Map.of("before", before, "after", after));

        int weightSum = enabledWeightSum(sortedRules());
        return new UpdateRuleResponse(toView(saved), warningsForWeightSum(weightSum));
    }

    /**
     * Validates and updates classification thresholds with optimistic locking and audit logging.
     */
    @Transactional
    public ClassificationThresholdsView updateThresholds(
            UpdateThresholdsRequest request,
            UUID actorUserId,
            String actorEmail) {
        validator.validateThresholds(request.suspiciousMin(), request.highRiskMin());

        RiskClassificationConfig config = loadThresholds();
        if (config.getVersion() != request.version()) {
            throw new ApiException(
                    ErrorCode.CONFIG_VERSION_CONFLICT,
                    "Classification thresholds were modified concurrently; reload and retry.");
        }

        Map<String, Object> before = Map.of(
                "suspiciousMin", (int) config.getSuspiciousMin(),
                "highRiskMin", (int) config.getHighRiskMin(),
                "version", config.getVersion());

        config.update(
                request.suspiciousMin().shortValue(),
                request.highRiskMin().shortValue(),
                actorUserId,
                clock.instant());
        RiskClassificationConfig saved = classificationRepository.saveAndFlush(config);

        Map<String, Object> after = Map.of(
                "suspiciousMin", (int) saved.getSuspiciousMin(),
                "highRiskMin", (int) saved.getHighRiskMin(),
                "version", saved.getVersion());

        auditService.record(
                AuditAction.CLASSIFICATION_THRESHOLDS_UPDATED,
                actorUserId,
                actorEmail,
                "ADMIN",
                "THRESHOLDS",
                String.valueOf(RiskClassificationConfig.SINGLETON_ID),
                Map.of("before", before, "after", after));

        return toThresholdsView(saved);
    }

    private List<FraudRuleConfiguration> sortedRules() {
        return ruleRepository.findAll().stream()
                .sorted(Comparator.comparingInt(c -> c.getRuleCode().ordinal()))
                .toList();
    }

    private RiskClassificationConfig loadThresholds() {
        return classificationRepository.findById(RiskClassificationConfig.SINGLETON_ID)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Classification thresholds not found."));
    }

    private static int enabledWeightSum(List<FraudRuleConfiguration> configs) {
        return configs.stream()
                .filter(FraudRuleConfiguration::isEnabled)
                .mapToInt(FraudRuleConfiguration::getWeight)
                .sum();
    }

    private static List<String> warningsForWeightSum(int weightSum) {
        if (weightSum == 100) {
            return List.of();
        }
        return List.of("Enabled rule weights sum to " + weightSum + " (recommended 100; scores are capped at 100).");
    }

    private static RuleConfigView toView(FraudRuleConfiguration c) {
        return new RuleConfigView(
                c.getRuleCode(),
                RuleMetadata.ruleName(c.getRuleCode()),
                RULE_DESCRIPTIONS.get(c.getRuleCode()),
                c.isEnabled(),
                c.getWeight(),
                c.getParams(),
                c.getVersion(),
                c.getUpdatedAt(),
                c.getUpdatedBy());
    }

    private static ClassificationThresholdsView toThresholdsView(RiskClassificationConfig c) {
        return new ClassificationThresholdsView(
                c.getSuspiciousMin(),
                c.getHighRiskMin(),
                c.getVersion(),
                c.getUpdatedAt(),
                c.getUpdatedBy());
    }
}
