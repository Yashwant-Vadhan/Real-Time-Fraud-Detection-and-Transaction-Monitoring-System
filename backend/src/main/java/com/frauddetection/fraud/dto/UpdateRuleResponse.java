package com.frauddetection.fraud.dto;

import java.util.List;

public record UpdateRuleResponse(
        RuleConfigView rule,
        List<String> warnings
) {
}
