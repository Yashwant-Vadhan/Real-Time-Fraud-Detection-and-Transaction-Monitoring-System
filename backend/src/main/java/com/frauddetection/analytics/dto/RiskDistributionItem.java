package com.frauddetection.analytics.dto;

/**
 * Risk classification count entry (DESIGN §10.5 D2).
 */
public record RiskDistributionItem(
        String classification,
        long count
) {
}
