package com.frauddetection.analytics.repository;

import com.frauddetection.analytics.dto.AnalyticsTrendPoint;
import com.frauddetection.analytics.dto.CustomerOverviewResponse.CustomerTrendPoint;
import com.frauddetection.analytics.dto.CustomerOverviewResponse.Totals;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only SQL aggregation repository for admin analytics (TECH_RULES §3.2).
 */
@Repository
public class AnalyticsQueryRepository {

    private final JdbcTemplate jdbcTemplate;

    public AnalyticsQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record TransactionCounts(
            long totalTransactions,
            long approved,
            long flagged,
            long blocked,
            long normal,
            long suspicious,
            long highRisk
    ) {
    }

    public record AlertCounts(
            long openAlerts,
            long confirmedFraud,
            long falsePositive
    ) {
    }

    /** Aggregates transaction counts by status and risk classification independently. */
    public TransactionCounts fetchTransactionCounts(Instant from, Instant to) {
        List<Object> params = new ArrayList<>();
        String where = buildTimeWhere("transaction_timestamp", from, to, params);
        String sql = """
                SELECT
                    COUNT(*) AS total_transactions,
                    COALESCE(SUM(CASE WHEN status = 'APPROVED' THEN 1 ELSE 0 END), 0) AS approved,
                    COALESCE(SUM(CASE WHEN status = 'FLAGGED' THEN 1 ELSE 0 END), 0) AS flagged,
                    COALESCE(SUM(CASE WHEN status = 'BLOCKED' THEN 1 ELSE 0 END), 0) AS blocked,
                    COALESCE(SUM(CASE WHEN risk_classification = 'NORMAL' THEN 1 ELSE 0 END), 0) AS normal,
                    COALESCE(SUM(CASE WHEN risk_classification = 'SUSPICIOUS' THEN 1 ELSE 0 END), 0) AS suspicious,
                    COALESCE(SUM(CASE WHEN risk_classification = 'HIGH_RISK' THEN 1 ELSE 0 END), 0) AS high_risk
                FROM transactions
                """ + where;

        return jdbcTemplate.queryForObject(sql, (rs, rowNum) -> new TransactionCounts(
                rs.getLong("total_transactions"),
                rs.getLong("approved"),
                rs.getLong("flagged"),
                rs.getLong("blocked"),
                rs.getLong("normal"),
                rs.getLong("suspicious"),
                rs.getLong("high_risk")), params.toArray());
    }

    /** Aggregates alert counts by investigation status. */
    public AlertCounts fetchAlertCounts(Instant from, Instant to) {
        List<Object> params = new ArrayList<>();
        String where = buildTimeWhere("created_at", from, to, params);
        String sql = """
                SELECT
                    COALESCE(SUM(CASE WHEN investigation_status = 'UNDER_INVESTIGATION' THEN 1 ELSE 0 END), 0) AS open_alerts,
                    COALESCE(SUM(CASE WHEN investigation_status = 'CONFIRMED_FRAUD' THEN 1 ELSE 0 END), 0) AS confirmed_fraud,
                    COALESCE(SUM(CASE WHEN investigation_status = 'FALSE_POSITIVE' THEN 1 ELSE 0 END), 0) AS false_positive
                FROM fraud_alerts
                """ + where;

        return jdbcTemplate.queryForObject(sql, (rs, rowNum) -> new AlertCounts(
                rs.getLong("open_alerts"),
                rs.getLong("confirmed_fraud"),
                rs.getLong("false_positive")), params.toArray());
    }

    /** Aggregates transaction counts grouped by risk classification. */
    public Map<String, Long> fetchRiskDistribution(Instant from, Instant to) {
        List<Object> params = new ArrayList<>();
        String where = buildTimeWhere("transaction_timestamp", from, to, params);
        String sql = "SELECT risk_classification, COUNT(*) AS cnt FROM transactions " + where + " GROUP BY risk_classification";

        Map<String, Long> counts = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            counts.put(rs.getString("risk_classification"), rs.getLong("cnt"));
        }, params.toArray());
        return counts;
    }

    /** Aggregates daily transaction counts in the configured timezone. */
    public Map<LocalDate, AnalyticsTrendPoint> fetchDailyTrend(Instant from, Instant to, String timezone) {
        String sql = """
                SELECT
                    date_trunc('day', transaction_timestamp AT TIME ZONE ?)::date AS bucket_date,
                    COUNT(*) AS total,
                    COALESCE(SUM(CASE WHEN risk_classification = 'NORMAL' THEN 1 ELSE 0 END), 0) AS normal,
                    COALESCE(SUM(CASE WHEN risk_classification = 'SUSPICIOUS' THEN 1 ELSE 0 END), 0) AS suspicious,
                    COALESCE(SUM(CASE WHEN risk_classification = 'HIGH_RISK' THEN 1 ELSE 0 END), 0) AS high_risk
                FROM transactions
                WHERE transaction_timestamp >= ? AND transaction_timestamp <= ?
                GROUP BY bucket_date
                ORDER BY bucket_date ASC
                """;

        Map<LocalDate, AnalyticsTrendPoint> byDate = new LinkedHashMap<>();
        jdbcTemplate.query(
                sql,
                rs -> {
                    Date sqlDate = rs.getDate("bucket_date");
                    LocalDate date = sqlDate.toLocalDate();
                    byDate.put(date, new AnalyticsTrendPoint(
                            date,
                            rs.getLong("total"),
                            rs.getLong("normal"),
                            rs.getLong("suspicious"),
                            rs.getLong("high_risk")));
                },
                timezone,
                Timestamp.from(from),
                Timestamp.from(to));
        return byDate;
    }

    public record CustomerSummaryStats(
            Totals totals,
            BigDecimal totalApprovedAmount
    ) {
    }

    /** Aggregates status totals and approved amount for a single customer. */
    public CustomerSummaryStats fetchCustomerSummary(UUID customerId) {
        String sql = """
                SELECT
                    COUNT(*) AS total,
                    COALESCE(SUM(CASE WHEN status = 'APPROVED' THEN 1 ELSE 0 END), 0) AS approved,
                    COALESCE(SUM(CASE WHEN status = 'FLAGGED' THEN 1 ELSE 0 END), 0) AS flagged,
                    COALESCE(SUM(CASE WHEN status = 'BLOCKED' THEN 1 ELSE 0 END), 0) AS blocked,
                    COALESCE(SUM(CASE WHEN status = 'APPROVED' THEN amount ELSE 0 END), 0) AS approved_amount
                FROM transactions
                WHERE customer_id = ?
                """;
        return jdbcTemplate.queryForObject(sql, (rs, rowNum) -> new CustomerSummaryStats(
                new Totals(
                        rs.getLong("total"),
                        rs.getLong("approved"),
                        rs.getLong("flagged"),
                        rs.getLong("blocked")),
                normalizeMoney(rs.getBigDecimal("approved_amount"))), customerId);
    }

    /** Aggregates risk classification counts for a single customer. */
    public Map<String, Long> fetchCustomerRiskDistribution(UUID customerId) {
        String sql = """
                SELECT risk_classification, COUNT(*) AS cnt
                FROM transactions
                WHERE customer_id = ?
                GROUP BY risk_classification
                """;
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            counts.put(rs.getString("risk_classification"), rs.getLong("cnt"));
        }, customerId);
        return counts;
    }

    /** Aggregates daily transaction count and approved spend for a single customer in the configured timezone. */
    public Map<LocalDate, CustomerTrendPoint> fetchCustomerDailyTrend(
            UUID customerId,
            Instant from,
            Instant to,
            String timezone) {
        String sql = """
                SELECT
                    date_trunc('day', transaction_timestamp AT TIME ZONE ?)::date AS bucket_date,
                    COUNT(*) AS cnt,
                    COALESCE(SUM(CASE WHEN status = 'APPROVED' THEN amount ELSE 0 END), 0) AS approved_amount
                FROM transactions
                WHERE customer_id = ? AND transaction_timestamp >= ? AND transaction_timestamp <= ?
                GROUP BY bucket_date
                ORDER BY bucket_date ASC
                """;
        Map<LocalDate, CustomerTrendPoint> byDate = new LinkedHashMap<>();
        jdbcTemplate.query(
                sql,
                rs -> {
                    LocalDate date = rs.getDate("bucket_date").toLocalDate();
                    byDate.put(date, new CustomerTrendPoint(
                            date,
                            rs.getLong("cnt"),
                            normalizeMoney(rs.getBigDecimal("approved_amount"))));
                },
                timezone,
                customerId,
                Timestamp.from(from),
                Timestamp.from(to));
        return byDate;
    }

    /** Counts unread notifications for a single customer. */
    public long fetchCustomerUnreadNotifications(UUID customerId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE customer_id = ? AND is_read = false",
                Long.class,
                customerId);
        return count != null ? count : 0L;
    }

    /** Counts open (UNDER_INVESTIGATION) alerts for a single customer. */
    public long fetchCustomerOpenAlerts(UUID customerId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fraud_alerts WHERE customer_id = ? AND investigation_status = 'UNDER_INVESTIGATION'",
                Long.class,
                customerId);
        return count != null ? count : 0L;
    }

    private static BigDecimal normalizeMoney(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static String buildTimeWhere(String column, Instant from, Instant to, List<Object> params) {
        List<String> clauses = new ArrayList<>();
        if (from != null) {
            clauses.add(column + " >= ?");
            params.add(Timestamp.from(from));
        }
        if (to != null) {
            clauses.add(column + " <= ?");
            params.add(Timestamp.from(to));
        }
        if (clauses.isEmpty()) {
            return "";
        }
        return " WHERE " + String.join(" AND ", clauses);
    }
}
