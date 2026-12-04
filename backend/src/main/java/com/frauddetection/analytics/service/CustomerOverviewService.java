package com.frauddetection.analytics.service;

import com.frauddetection.analytics.config.AnalyticsProperties;
import com.frauddetection.analytics.dto.CustomerOverviewResponse;
import com.frauddetection.analytics.dto.CustomerOverviewResponse.CustomerTrendPoint;
import com.frauddetection.analytics.dto.RiskDistributionItem;
import com.frauddetection.analytics.repository.AnalyticsQueryRepository;
import com.frauddetection.analytics.repository.AnalyticsQueryRepository.CustomerSummaryStats;
import com.frauddetection.customer.service.CurrentCustomerProvider;
import com.frauddetection.transaction.dto.TransactionResponse;
import com.frauddetection.transaction.service.TransactionQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only customer overview aggregation service (DESIGN §10.4 C2, §12).
 */
@Service
public class CustomerOverviewService {

    public static final int TREND_DAYS = 14;
    public static final int RECENT_LIMIT = 5;
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final List<String> CLASSIFICATIONS = List.of("NORMAL", "SUSPICIOUS", "HIGH_RISK");

    private final AnalyticsQueryRepository queryRepository;
    private final AnalyticsProperties analyticsProperties;
    private final TransactionQueryService transactionQueryService;
    private final CurrentCustomerProvider currentCustomerProvider;
    private final Clock clock;

    public CustomerOverviewService(
            AnalyticsQueryRepository queryRepository,
            AnalyticsProperties analyticsProperties,
            TransactionQueryService transactionQueryService,
            CurrentCustomerProvider currentCustomerProvider,
            Clock clock) {
        this.queryRepository = queryRepository;
        this.analyticsProperties = analyticsProperties;
        this.transactionQueryService = transactionQueryService;
        this.currentCustomerProvider = currentCustomerProvider;
        this.clock = clock;
    }

    /** Returns the dashboard overview restricted strictly to the authenticated customer. */
    @Transactional(readOnly = true)
    public CustomerOverviewResponse getCurrentOverview() {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        CustomerSummaryStats summary = queryRepository.fetchCustomerSummary(customerId);
        List<RiskDistributionItem> riskDistribution = buildDistribution(customerId);
        List<CustomerTrendPoint> trend = buildTrend(customerId);
        List<TransactionResponse> recent = transactionQueryService
                .listForCustomer(customerId, null, null, null, null, null, 0, RECENT_LIMIT, "transactionTimestamp,desc")
                .content();
        long unreadNotifications = queryRepository.fetchCustomerUnreadNotifications(customerId);
        long openAlerts = queryRepository.fetchCustomerOpenAlerts(customerId);

        return new CustomerOverviewResponse(
                summary.totals(),
                riskDistribution,
                summary.totalApprovedAmount(),
                trend,
                recent,
                unreadNotifications,
                openAlerts);
    }

    private List<RiskDistributionItem> buildDistribution(UUID customerId) {
        Map<String, Long> counts = queryRepository.fetchCustomerRiskDistribution(customerId);
        List<RiskDistributionItem> result = new ArrayList<>(CLASSIFICATIONS.size());
        for (String classification : CLASSIFICATIONS) {
            result.add(new RiskDistributionItem(classification, counts.getOrDefault(classification, 0L)));
        }
        return result;
    }

    private List<CustomerTrendPoint> buildTrend(UUID customerId) {
        ZoneId zone = analyticsProperties.zoneId();
        LocalDate endDay = clock.instant().atZone(zone).toLocalDate();
        LocalDate startDay = endDay.minusDays(TREND_DAYS - 1L);
        Instant from = startDay.atStartOfDay(zone).toInstant();
        Instant to = endDay.plusDays(1L).atStartOfDay(zone).toInstant().minusNanos(1);

        Map<LocalDate, CustomerTrendPoint> buckets =
                queryRepository.fetchCustomerDailyTrend(customerId, from, to, zone.getId());

        List<CustomerTrendPoint> series = new ArrayList<>(TREND_DAYS);
        for (LocalDate day = startDay; !day.isAfter(endDay); day = day.plusDays(1L)) {
            series.add(buckets.getOrDefault(day, new CustomerTrendPoint(day, 0L, ZERO_MONEY)));
        }
        return series;
    }
}
