# JMeter Load & Concurrency Test Results (`T6-011`)

## Test Environment & Machine Specification

| Component | Specification |
|---|---|
| **CPU** | Intel(R) Core(TM) i7-10750H @ 2.60 GHz (6 physical cores / 12 logical processors) |
| **Memory (Host RAM)** | 15.78 GiB |
| **Operating System** | Microsoft Windows 11 Home Single Language (Build 26200) |
| **Backend Runtime** | Eclipse Temurin OpenJDK `21.0.12.1+1-LTS`, Spring Boot `4.1.3` (`fraud-detection-backend-1.0.0-SNAPSHOT.jar`, `SPRING_PROFILES_ACTIVE=dev`) |
| **Security / Pool Config** | BCrypt cost factor `12` (default), HikariCP `maximum-pool-size=10`, `connection-timeout=5000 ms`, PostgreSQL `lock_timeout=10s` |
| **Database** | PostgreSQL `17.12` (Docker Desktop / WSL2 on `127.0.0.1:5432`, database `frauddb`) |
| **Load Generator** | Apache JMeter `5.6.3` (non-GUI CLI on same host against `http://127.0.0.1:8080`) |
| **Test Plan** | `tests/jmeter/fraud-detection-load-plan.jmx` (`T6-010`) |
| **Execution Date** | `2026-12-04` (local single-host run; synthetic `jmeter.*@example.test` accounts cleaned between runs) |

---

## Load Level Parameters

| Run | TG1 Unique Users (`threads`) | TG1 Ramp-Up (`rampUp`) | TG1 Loops (`loops`) | TG2 Same-Customer Threads (`sameCustomerThreads`) | TG2 Loops (`sameCustomerLoops`) | Raw Result File |
|---|---:|---:|---:|---:|---:|---|
| **10 Users** | 10 | 5 s | 3 | 5 | 3 | `docs/evidence/jmeter/jmeter-10-users.jtl` |
| **25 Users** | 25 | 10 s | 3 | 5 | 3 | `docs/evidence/jmeter/jmeter-25-users.jtl` |
| **50 Users** | 50 | 15 s | 3 | 10 | 3 | `docs/evidence/jmeter/jmeter-50-users.jtl` |

---

## Overall Results Summary (All Samplers)

| Load Level | Samples | Errors | Error Rate | Avg (ms) | Median p50 (ms) | p95 (ms) | p99 (ms) | Min (ms) | Max (ms) | Duration (s) | Throughput (req/s) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| **10 Users** *(cold JVM)* | 117 | 0 | 0.00% | 183.9 | 63 | 514 | 1318 | 14 | 1571 | 6.91 | 16.92 |
| **25 Users** *(warm JVM)* | 237 | 0 | 0.00% | 80.0 | 25 | 285 | 315 | 7 | 323 | 11.20 | 21.17 |
| **50 Users** *(warm JVM)* | 472 | 0 | 0.00% | 82.4 | 22 | 289 | 382 | 6 | 388 | 16.27 | 29.02 |

> **Note:** The 10-user run was executed immediately after backend startup (cold JVM/JIT and first Hikari/Hibernate pool initialization), which elevated the initial registration and screening latencies (`p95 = 514 ms`, `max = 1571 ms`). Subsequent warmed runs at 25 and 50 users completed with `p95 <= 289 ms` and `0.00%` error rate.

---

## Per-Sampler Breakdown

### 10 Virtual Users (`jmeter-10-users.jtl`)

| Sampler | Samples | Errors | Avg (ms) | p50 (ms) | p95 (ms) | Max (ms) | Throughput (req/s) |
|---|---:|---:|---:|---:|---:|---:|---:|
| `GET Reference Locations` | 1 | 0 | 44.0 | 44 | 44 | 44 | 22.73 |
| `Register Shared Concurrency Customer` | 1 | 0 | 452.0 | 452 | 452 | 452 | 2.21 |
| `Register Unique Customer` | 10 | 0 | 692.1 | 488 | 1571 | 1571 | 2.03 |
| `Login Shared Customer` | 5 | 0 | 427.8 | 423 | 500 | 500 | 3.84 |
| `Login Unique Customer` | 10 | 0 | 479.4 | 469 | 655 | 655 | 1.96 |
| `Create Transaction (Unique Customer)` | 30 | 0 | 81.5 | 62 | 270 | 271 | 6.09 |
| `Create Transaction (Same Customer)` | 15 | 0 | 229.1 | 264 | 405 | 405 | 10.74 |
| `List Transactions (Unique Customer)` | 30 | 0 | 27.9 | 21 | 74 | 76 | 6.19 |
| `List Transactions (Same Customer)` | 15 | 0 | 29.7 | 22 | 102 | 102 | 14.51 |

### 25 Virtual Users (`jmeter-25-users.jtl`)

| Sampler | Samples | Errors | Avg (ms) | p50 (ms) | p95 (ms) | Max (ms) | Throughput (req/s) |
|---|---:|---:|---:|---:|---:|---:|---:|
| `GET Reference Locations` | 1 | 0 | 32.0 | 32 | 32 | 32 | 31.25 |
| `Register Shared Concurrency Customer` | 1 | 0 | 276.0 | 276 | 276 | 276 | 3.62 |
| `Register Unique Customer` | 25 | 0 | 274.6 | 270 | 315 | 317 | 2.55 |
| `Login Shared Customer` | 5 | 0 | 305.6 | 307 | 312 | 312 | 4.47 |
| `Login Unique Customer` | 25 | 0 | 267.2 | 263 | 308 | 323 | 2.56 |
| `Create Transaction (Unique Customer)` | 75 | 0 | 26.4 | 26 | 35 | 41 | 7.87 |
| `Create Transaction (Same Customer)` | 15 | 0 | 44.7 | 45 | 57 | 57 | 15.18 |
| `List Transactions (Unique Customer)` | 75 | 0 | 9.5 | 9 | 13 | 15 | 7.89 |
| `List Transactions (Same Customer)` | 15 | 0 | 14.3 | 14 | 22 | 22 | 15.56 |

### 50 Virtual Users (`jmeter-50-users.jtl`)

| Sampler | Samples | Errors | Avg (ms) | p50 (ms) | p95 (ms) | Max (ms) | Throughput (req/s) |
|---|---:|---:|---:|---:|---:|---:|---:|
| `GET Reference Locations` | 1 | 0 | 30.0 | 30 | 30 | 30 | 33.33 |
| `Register Shared Concurrency Customer` | 1 | 0 | 258.0 | 258 | 258 | 258 | 3.88 |
| `Register Unique Customer` | 50 | 0 | 282.4 | 274 | 351 | 382 | 3.35 |
| `Login Shared Customer` | 10 | 0 | 354.7 | 364 | 388 | 388 | 7.74 |
| `Login Unique Customer` | 50 | 0 | 277.9 | 270 | 354 | 385 | 3.36 |
| `Create Transaction (Unique Customer)` | 150 | 0 | 23.6 | 23 | 32 | 37 | 10.27 |
| `Create Transaction (Same Customer)` | 30 | 0 | 61.7 | 59 | 99 | 116 | 23.85 |
| `List Transactions (Unique Customer)` | 150 | 0 | 8.3 | 8 | 11 | 16 | 10.29 |
| `List Transactions (Same Customer)` | 30 | 0 | 13.6 | 14 | 17 | 18 | 24.27 |

---

## Key Measured Observations

1. **Zero errors across all 826 requests:** Every request across 10-, 25-, and 50-user runs succeeded with HTTP `200`/`201` (`0.00%` error rate, zero `503 PROCESSING_BUSY` lock timeouts, zero connection-pool timeouts).
2. **Synchronous transaction screening latency:** Under warmed load, `POST /api/v1/customer/transactions` for unique customers averaged `26.4 ms` (`p95 = 35 ms`) at 25 users and `23.6 ms` (`p95 = 32 ms`) at 50 users.
3. **Same-customer serialization overhead:** Under `FOR UPDATE` row locking (`TG2`), same-customer `POST /api/v1/customer/transactions` averaged `44.7 ms` (`p95 = 57 ms`) with 5 concurrent threads and `61.7 ms` (`p95 = 99 ms`) with 10 concurrent threads, confirming deterministic serialization without lock starvation.
4. **Auth latency dominated by BCrypt-12:** Registration and login averaged `267–355 ms` under warmed load, which is expected CPU work for BCrypt strength `12` (`TECH_RULES §13.3`).
5. **Measurement scope:** Results reflect single-host execution (JMeter, Spring Boot JVM, and Dockerized PostgreSQL sharing the same 6-core / 15.78 GiB Windows laptop) and do not extrapolate beyond the measured 50-user workload.
