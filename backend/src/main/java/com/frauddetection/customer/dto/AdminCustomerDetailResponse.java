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
        Stats stats
) {
    public record Stats(
            ByClassification byClassification,
            ByStatus byStatus,
            BigDecimal totalApprovedAmount
    ) {
    }

    public record ByClassification(
            long normal,
            long suspicious,
            long highRisk
    ) {
    }

    public record ByStatus(
            long approved,
            long flagged,
            long blocked
    ) {
    }
}
