package com.frauddetection.analytics.dto;

import com.frauddetection.transaction.dto.TransactionResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Customer dashboard overview payload (DESIGN §10.4 C2).
 */
public record CustomerOverviewResponse(
        Totals totals,
        List<RiskDistributionItem> riskDistribution,
        BigDecimal totalApprovedAmount,
        List<CustomerTrendPoint> trend,
        List<TransactionResponse> recentTransactions,
        long unreadNotifications,
        long openAlerts
) {
    public record Totals(
            long total,
            long approved,
            long flagged,
            long blocked
    ) {
    }

    public record CustomerTrendPoint(
            LocalDate date,
            long count,
            BigDecimal amount
    ) {
    }
}
