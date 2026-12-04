package com.frauddetection.analytics.dto;

import java.time.LocalDate;

/**
 * Daily transaction volume bucketed by risk classification (DESIGN §10.5 D3).
 */
public record AnalyticsTrendPoint(
        LocalDate date,
        long total,
        long normal,
        long suspicious,
        long highRisk
) {
}
