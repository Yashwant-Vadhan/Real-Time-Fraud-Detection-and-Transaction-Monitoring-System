package com.frauddetection.analytics.dto;

/**
 * System-wide transaction and alert summary counts (DESIGN §10.5 D1).
 */
public record AnalyticsSummaryResponse(
        long totalTransactions,
        long approved,
        long flagged,
        long blocked,
        long normal,
        long suspicious,
        long highRisk,
        long openAlerts,
        long confirmedFraud,
        long falsePositive
) {
}
