package com.frauddetection.fraud.dto;

import com.frauddetection.fraud.domain.RuleCode;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record RuleConfigView(
        RuleCode ruleCode,
        String name,
        String description,
        boolean enabled,
        int weight,
        Map<String, Object> params,
        long version,
        Instant updatedAt,
        UUID updatedBy
) {
}
