package com.frauddetection.fraud.dto;

import java.time.Instant;
import java.util.UUID;

public record ClassificationThresholdsView(
        int suspiciousMin,
        int highRiskMin,
        long version,
        Instant updatedAt,
        UUID updatedBy
) {
}
