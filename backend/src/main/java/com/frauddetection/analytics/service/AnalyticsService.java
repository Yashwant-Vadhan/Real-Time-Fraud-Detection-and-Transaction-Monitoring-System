package com.frauddetection.analytics.service;

import com.frauddetection.analytics.config.AnalyticsProperties;
import com.frauddetection.analytics.dto.AnalyticsSummaryResponse;
import com.frauddetection.analytics.dto.AnalyticsTrendPoint;
import com.frauddetection.analytics.dto.RiskDistributionItem;
import com.frauddetection.analytics.repository.AnalyticsQueryRepository;
import com.frauddetection.analytics.repository.AnalyticsQueryRepository.AlertCounts;
import com.frauddetection.analytics.repository.AnalyticsQueryRepository.TransactionCounts;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Read-only analytics aggregation service for admin dashboards (DESIGN §10.5 D1-D3, §12).
 */
@Service
public class AnalyticsService {

    public static final int MIN_TREND_DAYS = 1;
    public static final int MAX_TREND_DAYS = 90;
    private static final List<String> CLASSIFICATIONS = List.of("NORMAL", "SUSPICIOUS", "HIGH_RISK");

    private final AnalyticsQueryRepository queryRepository;
    private final AnalyticsProperties analyticsProperties;
    private final Clock clock;

    public AnalyticsService(
            AnalyticsQueryRepository queryRepository,
            AnalyticsProperties analyticsProperties,
            Clock clock) {
        this.queryRepository = queryRepository;
        this.analyticsProperties = analyticsProperties;
        this.clock = clock;
    }

    /** Returns system-wide transaction and alert summary counts for the optional date range. */
    @Transactional(readOnly = true)
    public AnalyticsSummaryResponse getSummary(Instant from, Instant to) {
        validateRange(from, to);
        TransactionCounts tx = queryRepository.fetchTransactionCounts(from, to);
        AlertCounts alerts = queryRepository.fetchAlertCounts(from, to);
        return new AnalyticsSummaryResponse(
                tx.totalTransactions(),
                tx.approved(),
                tx.flagged(),
                tx.blocked(),
                tx.normal(),
                tx.suspicious(),
                tx.highRisk(),
                alerts.openAlerts(),
                alerts.confirmedFraud(),
                alerts.falsePositive());
    }

    /** Returns transaction counts for all three risk classifications for the optional date range. */
    @Transactional(readOnly = true)
    public List<RiskDistributionItem> getRiskDistribution(Instant from, Instant to) {
        validateRange(from, to);
        Map<String, Long> counts = queryRepository.fetchRiskDistribution(from, to);
        List<RiskDistributionItem> result = new ArrayList<>(CLASSIFICATIONS.size());
        for (String classification : CLASSIFICATIONS) {
            result.add(new RiskDistributionItem(classification, counts.getOrDefault(classification, 0L)));
        }
        return result;
    }

    /** Returns daily transaction counts in {@code app.analytics.timezone} with missing days zero-filled. */
    @Transactional(readOnly = true)
    public List<AnalyticsTrendPoint> getTrend(int days) {
        if (days < MIN_TREND_DAYS || days > MAX_TREND_DAYS) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "'days' must be between " + MIN_TREND_DAYS + " and " + MAX_TREND_DAYS);
        }

        ZoneId zone = analyticsProperties.zoneId();
        LocalDate endDay = clock.instant().atZone(zone).toLocalDate();
        LocalDate startDay = endDay.minusDays(days - 1L);
        Instant from = startDay.atStartOfDay(zone).toInstant();
        Instant to = endDay.plusDays(1L).atStartOfDay(zone).toInstant().minusNanos(1);

        Map<LocalDate, AnalyticsTrendPoint> buckets =
                queryRepository.fetchDailyTrend(from, to, zone.getId());

        List<AnalyticsTrendPoint> series = new ArrayList<>(days);
        for (LocalDate day = startDay; !day.isAfter(endDay); day = day.plusDays(1L)) {
            series.add(buckets.getOrDefault(day, new AnalyticsTrendPoint(day, 0L, 0L, 0L, 0L)));
        }
        return series;
    }

    private static void validateRange(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "'from' must not be after 'to'");
        }
    }
}
