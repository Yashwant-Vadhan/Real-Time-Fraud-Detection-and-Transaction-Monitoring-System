package com.frauddetection.fraud.dto;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record UpdateRuleRequest(
        @NotNull(message = "enabled is required")
        Boolean enabled,

        @NotNull(message = "weight is required")
        Integer weight,

        @NotNull(message = "params is required")
        Map<String, Object> params,

        @NotNull(message = "version is required")
        Long version
) {
}
