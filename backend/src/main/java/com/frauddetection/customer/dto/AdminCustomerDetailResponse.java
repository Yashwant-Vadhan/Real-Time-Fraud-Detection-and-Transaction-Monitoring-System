package com.frauddetection.customer.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Admin customer detail response matching DESIGN §10.5 D13.
 */
public record AdminCustomerDetailResponse(
        UUID id,
        String name,
        String email,
        String registeredLocation,
        boolean enabled,
        Instant createdAt,
        long transactionCount,
        long alertCount,
        Instant lastLoginAt,
        CustomerStats stats
) {
    public record ClassificationStats(long normal, long suspicious, long highRisk) {
    }

    public record StatusStats(long approved, long flagged, long blocked) {
    }

    public record CustomerStats(
            ClassificationStats byClassification,
            StatusStats byStatus,
            BigDecimal totalApprovedAmount
    ) {
    }
}
