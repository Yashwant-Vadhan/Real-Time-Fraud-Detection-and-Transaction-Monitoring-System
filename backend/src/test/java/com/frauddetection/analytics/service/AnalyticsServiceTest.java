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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock
    private AnalyticsQueryRepository queryRepository;

    @Test
    void returnsCombinedSummaryAndZeroFilledDistribution() {
        AnalyticsProperties props = new AnalyticsProperties();
        Clock clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC);
        AnalyticsService service = new AnalyticsService(queryRepository, props, clock);

        when(queryRepository.fetchTransactionCounts(null, null))
                .thenReturn(new TransactionCounts(10, 6, 3, 1, 6, 3, 1));
        when(queryRepository.fetchAlertCounts(null, null))
                .thenReturn(new AlertCounts(2, 1, 1));
        when(queryRepository.fetchRiskDistribution(null, null))
                .thenReturn(Map.of("NORMAL", 6L, "HIGH_RISK", 1L));

        AnalyticsSummaryResponse summary = service.getSummary(null, null);
        assertThat(summary.totalTransactions()).isEqualTo(10);
        assertThat(summary.approved()).isEqualTo(6);
        assertThat(summary.flagged()).isEqualTo(3);
        assertThat(summary.blocked()).isEqualTo(1);
        assertThat(summary.openAlerts()).isEqualTo(2);
        assertThat(summary.confirmedFraud()).isEqualTo(1);
        assertThat(summary.falsePositive()).isEqualTo(1);

        List<RiskDistributionItem> dist = service.getRiskDistribution(null, null);
        assertThat(dist).containsExactly(
                new RiskDistributionItem("NORMAL", 6L),
                new RiskDistributionItem("SUSPICIOUS", 0L),
                new RiskDistributionItem("HIGH_RISK", 1L));
    }

    @Test
    void zeroFillsMissingDaysInAsiaKolkataBuckets() {
        AnalyticsProperties props = new AnalyticsProperties();
        props.setTimezone("Asia/Kolkata");
        // 2026-12-03T19:00:00Z is 2026-12-04T00:30:00+05:30 in Asia/Kolkata
        Clock clock = Clock.fixed(Instant.parse("2026-12-03T19:00:00Z"), ZoneOffset.UTC);
        AnalyticsService service = new AnalyticsService(queryRepository, props, clock);

        LocalDate dec2 = LocalDate.of(2026, 12, 2);
        LocalDate dec3 = LocalDate.of(2026, 12, 3);
        LocalDate dec4 = LocalDate.of(2026, 12, 4);

        when(queryRepository.fetchDailyTrend(any(), any(), eq("Asia/Kolkata")))
                .thenReturn(Map.of(dec4, new AnalyticsTrendPoint(dec4, 3L, 2L, 1L, 0L)));

        List<AnalyticsTrendPoint> trend = service.getTrend(3);
        assertThat(trend).containsExactly(
                new AnalyticsTrendPoint(dec2, 0L, 0L, 0L, 0L),
                new AnalyticsTrendPoint(dec3, 0L, 0L, 0L, 0L),
                new AnalyticsTrendPoint(dec4, 3L, 2L, 1L, 0L));
    }

    @Test
    void rejectsInvalidRangeAndDaysBounds() {
        AnalyticsProperties props = new AnalyticsProperties();
        Clock clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC);
        AnalyticsService service = new AnalyticsService(queryRepository, props, clock);

        Instant t1 = Instant.parse("2026-12-04T12:00:00Z");
        Instant t0 = Instant.parse("2026-12-04T10:00:00Z");

        assertThatThrownBy(() -> service.getSummary(t1, t0))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> service.getTrend(0))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> service.getTrend(91))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }
}
