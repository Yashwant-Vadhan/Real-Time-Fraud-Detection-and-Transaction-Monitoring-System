package com.frauddetection.fraud.controller;

import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.dto.ClassificationThresholdsView;
import com.frauddetection.fraud.dto.RulesOverviewResponse;
import com.frauddetection.fraud.dto.UpdateRuleRequest;
import com.frauddetection.fraud.dto.UpdateRuleResponse;
import com.frauddetection.fraud.dto.UpdateThresholdsRequest;
import com.frauddetection.fraud.service.RuleConfigService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminRuleController {

    private final RuleConfigService ruleConfigService;
    private final UserQueryService userQueryService;

    public AdminRuleController(RuleConfigService ruleConfigService, UserQueryService userQueryService) {
        this.ruleConfigService = ruleConfigService;
        this.userQueryService = userQueryService;
    }

    @GetMapping("/rules")
    public RulesOverviewResponse getRules() {
        return ruleConfigService.getOverview();
    }

    @PutMapping("/rules/{ruleCode}")
    public UpdateRuleResponse updateRule(
            @PathVariable RuleCode ruleCode,
            @Valid @RequestBody UpdateRuleRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        String actorEmail = resolveEmail(actorId);
        return ruleConfigService.updateRule(ruleCode, request, actorId, actorEmail);
    }

    @PutMapping("/classification-thresholds")
    public ClassificationThresholdsView updateThresholds(
            @Valid @RequestBody UpdateThresholdsRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        String actorEmail = resolveEmail(actorId);
        return ruleConfigService.updateThresholds(request, actorId, actorEmail);
    }

    private String resolveEmail(UUID actorId) {
        return userQueryService.findById(actorId)
                .map(UserQueryService.UserSummaryView::email)
                .orElse(null);
    }
}
