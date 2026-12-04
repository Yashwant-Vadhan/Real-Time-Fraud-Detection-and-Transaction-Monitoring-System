package com.frauddetection.analytics.controller;

import com.frauddetection.analytics.dto.AnalyticsSummaryResponse;
import com.frauddetection.analytics.dto.AnalyticsTrendPoint;
import com.frauddetection.analytics.dto.RiskDistributionItem;
import com.frauddetection.analytics.service.AnalyticsService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Read-only admin analytics endpoints (DESIGN §10.5 D1-D3).
 */
@RestController
@RequestMapping("/api/v1/admin/analytics")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAnalyticsController {

    private final AnalyticsService analyticsService;

    public AdminAnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/summary")
    public AnalyticsSummaryResponse getSummary(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return analyticsService.getSummary(from, to);
    }

    @GetMapping("/risk-distribution")
    public List<RiskDistributionItem> getRiskDistribution(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        return analyticsService.getRiskDistribution(from, to);
    }

    @GetMapping("/trend")
    public List<AnalyticsTrendPoint> getTrend(@RequestParam(defaultValue = "14") int days) {
        return analyticsService.getTrend(days);
    }
}
