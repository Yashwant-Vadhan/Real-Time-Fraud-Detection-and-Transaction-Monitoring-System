package com.frauddetection.fraud.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateThresholdsRequest(
        @NotNull(message = "suspiciousMin is required")
        Integer suspiciousMin,

        @NotNull(message = "highRiskMin is required")
        Integer highRiskMin,

        @NotNull(message = "version is required")
        Long version
) {
}
