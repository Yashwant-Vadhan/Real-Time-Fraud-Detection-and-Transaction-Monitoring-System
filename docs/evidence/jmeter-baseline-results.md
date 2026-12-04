# JMeter Baseline Performance Results (`T6-011`)

**Date:** 2026-12-04  
**Owner:** Vishal Khanna (`VK`)  
**Plan:** `tests/jmeter/fraud-detection-load-plan.jmx` (`rampUp=5s`, `loops=3`, `sameCustomerThreads=5`, `sameCustomerLoops=3`)  
**Tool:** Apache JMeter `5.6.3` (non-GUI mode)

## Machine & Environment Specs
- **CPU:** AMD Ryzen 7 7840HS w/ Radeon 780M Graphics (8 physical cores / 16 logical processors)
- **Memory:** 15.3 GB RAM
- **OS / Runtime:** Windows 11, Java 21 (`21.0.13.1+2`), Spring Boot (`dev` profile), PostgreSQL 17 (`frauddb`)

## Overall Results Across Load Tiers

| Virtual Users (`uniqueUsers` + `sameCustomerThreads`) | Samples | Error Rate | Avg (ms) | Min (ms) | p95 (ms) | Max (ms) | Throughput (req/s) |
|---|---:|---:|---:|---:|---:|---:|---:|
| `10` (+ 5 concurrent) | 117 | 0.00% | 80.5 | 7 | 299 | 330 | 18.94 |
| `25` (+ 5 concurrent) | 237 | 0.00% | 88.2 | 6 | 333 | 370 | 35.35 |
| `50` (+ 5 concurrent) | 437 | 0.00% | 106.4 | 6 | 408 | 461 | 63.45 |

## Transaction Endpoint Breakdown (`p95` / `avg`)

| Load Tier | `Create Transaction (Unique)` avg / p95 | `List Transactions (Unique)` avg / p95 | `Create Transaction (Same Customer)` avg / p95 |
|---|---:|---:|---:|
| `10` users | 25.8 ms / 34 ms | 8.7 ms / 10 ms | 34.5 ms / 45 ms |
| `25` users | 24.6 ms / 32 ms | 8.4 ms / 11 ms | 34.5 ms / 43 ms |
| `50` users | 24.8 ms / 35 ms | 9.0 ms / 13 ms | 35.7 ms / 49 ms |

## Measured Target (`NFR-PERF-01`)
- **25-user overall p95 (including BCrypt register/login):** `333 ms` (`0.00%` error), confirming PRD §7's `p95 <= 500 ms at 25 users` target.
- **Transaction pipeline (`POST /api/v1/customer/transactions`) p95:** `<= 50 ms` across 10, 25, and 50 concurrent users, including under 5-thread same-customer advisory lock contention (`43–49 ms` p95, `0` lock timeouts).
