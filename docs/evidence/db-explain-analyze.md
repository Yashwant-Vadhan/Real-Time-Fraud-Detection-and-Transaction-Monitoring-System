# Database Performance & `EXPLAIN ANALYZE` Report (`T6-014`)

- **Database:** PostgreSQL `17.12` (`fraud-postgres`, `frauddb_test`)
- **Synthetic Dataset:** `100` customers (`customer_profiles`), `100,000` transactions (`transactions`), `10,000` risk assessments (`risk_assessments`), `10,000` alerts (`fraud_alerts`), followed by `ANALYZE` on all tables.
- **Note:** Synthetic test rows were truncated after capture and `V3` rule/classification seed rows were restored.

## Summary of Query Plans & Timings

| # | Query Category | Operation | Index / Plan Node Used | Planning Time | Execution Time |
| --- | --- | --- | --- | --- | --- |
| 1 | History (`countSince`) | `count(*)` by `customer_id`, `transaction_timestamp >= now() - 1h` | `Bitmap Index Scan on idx_txn_customer_ts` | `0.305 ms` | `0.178 ms` |
| 2 | History (`entriesSince`) | `ORDER BY transaction_timestamp DESC LIMIT 1000` | `Bitmap Index Scan on idx_txn_customer_ts` | `0.401 ms` | `0.154 ms` |
| 3 | History (`approvedAmounts`) | `status = 'APPROVED'`, 30d window, `LIMIT 1000` | `Bitmap Index Scan on idx_txn_customer_status_ts` | `1.316 ms` | `6.334 ms` |
| 4 | History (`maxApprovedAmount`) | `max(amount)` `APPROVED`, 30d window | `Bitmap Index Scan on idx_txn_customer_status_ts` | `0.689 ms` | `2.051 ms` |
| 5 | History (`countApproved`) | `count(*)` `APPROVED`, 30d window | `Bitmap Index Scan on idx_txn_customer_status_ts` | `0.233 ms` | `2.044 ms` |
| 6 | History (`approvedLocations`) | `DISTINCT location_normalized` `APPROVED`, 30d | `Bitmap Index Scan on idx_txn_customer_status_ts` + `HashAggregate` | `0.295 ms` | `2.269 ms` |
| 7 | History (`repeatedTxn`) | `customer_id`, `merchant_normalized`, `amount BETWEEN`, 10m | `Index Scan using idx_txn_customer_merchant_ts` | `0.239 ms` | `0.050 ms` |
| 8 | List (Customer Txns) | `customer_id` + `ORDER BY transaction_timestamp DESC LIMIT 20` | `Index Scan using idx_txn_customer_ts` | `0.255 ms` | `0.071 ms` |
| 9 | List (Admin Txns) | `ORDER BY transaction_timestamp DESC LIMIT 20` | `Index Scan using idx_txn_ts` | `0.073 ms` | `0.036 ms` |
| 10 | List (Admin Alerts) | `investigation_status = 'UNDER_INVESTIGATION' ORDER BY created_at DESC LIMIT 20` | `Index Scan using idx_fraud_alerts_created` | `0.304 ms` | `0.045 ms` |
| 11 | Analytics (`fetchTransactionCounts`) | 30-day status & classification aggregation | `Parallel Seq Scan on transactions` + `Finalize Aggregate` | `0.241 ms` | `66.568 ms` |
| 12 | Analytics (`fetchAlertCounts`) | 30-day alert status aggregation | `Seq Scan on fraud_alerts` + `Aggregate` | `0.218 ms` | `5.075 ms` |
| 13 | Analytics (`fetchDailyTrend`) | 30-day `date_trunc('day', transaction_timestamp AT TIME ZONE 'Asia/Kolkata')` | `Seq Scan on transactions` + `Sort (external merge Disk: 2096kB)` + `GroupAggregate` | `0.258 ms` | `133.709 ms` |

## Findings

1. **History-Adapter Queries (Queries 1–7):** All 7 history-adapter queries used their intended V2 composite indexes (`idx_txn_customer_ts`, `idx_txn_customer_status_ts`, `idx_txn_customer_merchant_ts`) with sub-7 ms execution times even with 1,000 rows per customer and 100,000 total rows.
2. **List Endpoints (Queries 8–10):** Customer transaction list, admin transaction list, and admin alert list all executed in `< 0.1 ms` via `Index Scan` without sorting overhead.
3. **Slowest Queries (Analytics, Queries 11 & 13):**
   - `fetchDailyTrend` (`133.709 ms`) and `fetchTransactionCounts` (`66.568 ms`) performed full/parallel sequential scans when the 30-day range matched all 100,000 rows, and `fetchDailyTrend` spilled `2096 kB` to disk during `Sort` before `GroupAggregate`.
   - For interactive admin analytics over 100k rows, `< 140 ms` is well within latency budgets; `T6-017` can evaluate whether any covering/partial index or `work_mem` tuning is needed if the dataset grows further.

## Index Tuning Assessment (`T6-017`)

- **Decision:** **No `V6` index migration is needed.**
- **Rationale:**
  1. All 7 `JpaTransactionHistoryAdapter` queries and all 3 list queries already use their intended V2/V4 composite indexes (`idx_txn_customer_ts`, `idx_txn_customer_status_ts`, `idx_txn_customer_merchant_ts`, `idx_txn_ts`, `idx_fraud_alerts_created`) and execute in `0.036 ms – 6.334 ms` on 100,000 rows.
  2. The 3 analytics queries (`fetchTransactionCounts`, `fetchAlertCounts`, `fetchDailyTrend`) aggregate across all rows in the requested time window (`100%` of the 100,000 rows in the 30-day test), where PostgreSQL's planner intentionally chooses `Parallel Seq Scan` / `Seq Scan` over an index scan (`5.075 ms – 133.709 ms`). Adding an extra index would add write overhead to `transactions` without improving full-window aggregation.
