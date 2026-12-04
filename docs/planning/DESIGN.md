# DESIGN — Real-Time Fraud Detection and Transaction Monitoring System

| | |
|---|---|
| **Version** | 1.0 (planning baseline) · 2026-12-04 |
| **Normative for** | Architecture, modules, processing pipeline, database schema, rule algorithms, API contracts, UI/UX structure, technical decisions |
| **Depends on** | [PRD.md](PRD.md) (requirements and defaults — Appendix A is canonical) |
| **Companions** | [TECH_RULES.md](TECH_RULES.md) · [todo.md](todo.md) · [../../README.md](../../README.md) |

Conventions: JSON is `camelCase`; DB is `snake_case`; enums are `UPPER_SNAKE`; money is `NUMERIC(12,2)` / `BigDecimal` in INR; all instants are UTC ISO-8601 (`2026-12-04T09:15:30.123Z`); all ids are UUIDs unless stated.

---

## 1. Purpose
This document gives an implementing agent enough detail to build the system without guessing: module boundaries, the transaction-processing pipeline, every table and column, rule algorithms, the full REST contract and the screen-by-screen UI. Where a choice was interpretive it is a **Decision** (`D-xx`, §14).

---

## 2. Architecture

### 2.1 Overview
```
                 ┌───────────────────────────── Browser ─────────────────────────────┐
                 │  React SPA (Vite, TypeScript)  — customer & admin experiences     │
                 └───────────────────────────────┬───────────────────────────────────┘
                                                 │ HTTPS/JSON, Bearer JWT
┌────────────────────────────────────────────────▼────────────────────────────────────────────────┐
│ Spring Boot modular monolith (single deployable JAR)                                            │
│  Controller → Service → Repository   (+ DTOs, security, exception handling)                      │
│                                                                                                  │
│  auth  customer  transaction ──► risk ──► fraud (rule SPI + 5 rules)                             │
│    │       │         │  ▲                    ▲                                                   │
│    │       │         │  └── TransactionHistoryPort (defined in fraud, implemented in transaction) │
│    ▼       ▼         ▼                                                                           │
│  audit  notification  alert ──► investigation (notes, history, cases)   analytics (read-only)    │
│  simulation (auto-run + scenarios) ──uses──► transaction.TransactionProcessingService            │
└───────────────────────────────────────────────┬──────────────────────────────────────────────────┘
                                                │ JDBC (HikariCP), Flyway migrations
                                         ┌──────▼──────┐
                                         │ PostgreSQL  │  frauddb (app) · frauddb_test (tests)
                                         └─────────────┘
Independent CI/CD plane (Docker Compose, local):  Jenkins → Maven → SonarQube (Quality Gate) → Artifactory
```
The Jenkins pipeline is independent of runtime: it builds, tests, analyses and publishes the JAR; the runtime never depends on Jenkins/Sonar/Artifactory.

### 2.2 Modules and responsibilities
| # | Module (package under `com.frauddetection`) | Responsibilities | Owns tables |
|---|---|---|---|
| 1 | `auth` | Registration, login, JWT, admin bootstrap, login throttling, user entity | `users` |
| 2 | `customer` | Customer profile, admin customer queries, enable/disable | `customer_profiles` |
| 3 | `transaction` | Transaction entity, history queries, **`TransactionProcessingService`** (pipeline orchestrator), customer/admin queries | `transactions` |
| 4 | `simulation` | Synthetic generator, auto-run manager, fraud-scenario service, limits | — (in-memory runs) |
| 5 | `fraud` | Rule SPI (`FraudRule`), five rules, rule engine, rule configuration service/validator, `TransactionHistoryPort` | `fraud_rule_configurations`, `risk_classification_config` |
| 6 | `risk` | Scoring engine, classifier, status mapper, explanation builder, assessment persistence | `risk_assessments` |
| 7 | `alert` | Alert generation and queries | `fraud_alerts` |
| 8 | `investigation` | Status state machine, notes, history, fraud cases | `fraud_cases`, `investigation_notes`, `investigation_status_history` |
| 9 | `analytics` | Read-only aggregates for admin/customer dashboards | — |
| 10 | `audit` | Append-only audit log write/read | `audit_logs` |
| + | `notification` | In-app notifications | `notifications` |
| + | `common` | Config, security config, exception handling, `ApiError`, `PageResponse`, clock, request-id filter | — |

### 2.3 Package layout (per module)
```
com.frauddetection.<module>
 ├── controller/   REST controllers (thin: map HTTP ↔ DTO, no business logic)
 ├── service/      business logic, @Transactional boundaries
 ├── repository/   Spring Data JPA repositories (own module's entities only)
 ├── domain/       JPA entities, enums, value objects
 └── dto/          request/response records
```

### 2.4 Dependency rules (enforced by review; NFR-MNT-01)
1. `controller → service → repository` within a module; controllers never call repositories.
2. A module uses another module **only through that module's `service` classes or published ports/interfaces**, never its repositories or entities' internals.
3. `fraud` must not depend on `transaction` — it depends on the `TransactionHistoryPort` interface it declares; `transaction.service.JpaTransactionHistoryAdapter` implements it (dependency inversion, avoids cycles).
4. Allowed call direction for the screening path: `transaction → risk → fraud`, then `transaction → alert → notification`; `investigation → alert`; `simulation → transaction`.
5. **Exception:** `analytics` has its own read-only query repository allowed to aggregate across tables (reporting read model). It never writes.
6. DTO records are the only types crossing the controller boundary; entities are never serialized.

---

## 3. Transaction processing pipeline

### 3.1 Sequence (`TransactionProcessingService.process(ProcessTransactionCommand)`)
Single `@Transactional` method (one DB transaction):
1. **Lock** the customer: `SELECT … FROM customer_profiles WHERE id = :id FOR UPDATE` (JPA `PESSIMISTIC_WRITE`). Serializes all screening for that customer (D-09).
2. `now = clock.instant()` (server clock; clients cannot supply a timestamp).
3. Normalize `merchantNormalized`, `locationNormalized` (trim, lower-case, collapse whitespace).
4. Load an immutable **config snapshot** (`FraudRuleConfigReader`): 5 rule configs + thresholds.
5. Build `RuleContext` (candidate transaction, customer profile, snapshot, `TransactionHistoryPort`). History queries exclude the candidate because it is not yet persisted.
6. `FraudRuleEngine.evaluate(ctx)` → for each **enabled** rule, in fixed order `HIGH_VALUE, REPEATED_TXN, UNUSUAL_SPENDING, UNUSUAL_LOCATION, HIGH_FREQUENCY`, a `RuleResult`.
7. `RiskScoringEngine.score(results, snapshot)` → `rawScore`, `riskScore = min(100, raw)`, per-rule contributions.
8. `RiskClassifier` → classification; `TransactionStatusMapper` → status.
9. `ExplanationBuilder` → explanation text.
10. Persist `Transaction` (with denormalized `risk_score`, `risk_classification`, `status`) and immutable `RiskAssessment` (`triggered_rules`, `explanation`, `config_snapshot`).
11. If classification ≠ NORMAL: `AlertService.createFor(...)` (alert + initial history row), `NotificationService.createFor(...)`, audit `ALERT_CREATED` (actor system).
12. Return `TransactionDetailResponse`.
Any exception rolls back everything (no orphan assessment/alert).

### 3.2 Concurrency
The row lock in step 1 guarantees that two concurrent requests for the same customer see each other's committed history in order, so frequency/repeat counts are deterministic. Different customers do not block each other. Lock timeout: `jakarta` + `SET LOCAL lock_timeout = '10s'` (TECH_RULES §6.8) → 503 `PROCESSING_BUSY`. Verified by `T3-021`.

### 3.3 Temporary stub (Phase 2 only)
Before Phase 3, `TransactionProcessingService` calls a `RiskEvaluator` port implemented by `NoOpRiskEvaluator` (score 0, NORMAL, APPROVED). It is explicitly temporary and **must be deleted in `T3-012`**; it is never to be presented as completed detection.

---

## 4. Security design

### 4.1 Authentication
* **JWT (D-03):** HS256, produced/validated with Spring Security OAuth2 Resource Server (Nimbus). Claims: `iss` = `fraud-detection-system`, `sub` = user id, `role` = `CUSTOMER|ADMIN`, `iat`, `exp` (default 60 min). Secret from `APP_JWT_SECRET` (≥ 32 bytes; startup fails otherwise).
* A custom `JwtAuthenticationConverter` maps `role` → `ROLE_<role>` and **reloads the user** to reject disabled accounts (`FR-AUTH-06`) on each request.
* Stateless: no server session; `logout` is client-side token discard. CSRF disabled (bearer tokens, no cookies).
* Passwords: BCrypt, strength from `app.security.bcrypt-strength` (12 default; 4 in `test`).
* Frontend stores the token in `sessionStorage` (cleared on tab close) and sends `Authorization: Bearer`.

### 4.2 Route authorization
| Pattern | Access |
|---|---|
| `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /api/v1/reference/locations`, `GET /actuator/health` | public |
| `GET /api/v1/auth/me` | any authenticated |
| `/api/v1/customer/**` | `ROLE_CUSTOMER` |
| `/api/v1/admin/**` | `ROLE_ADMIN` |
| anything else | denied (authenticated required; no match = 404/401) |

### 4.3 Ownership rule
Customer endpoints resolve the customer from the token (`sub` → `users.id` → `customer_profiles.user_id`). Queries always include `customer_id = :me`; a foreign id yields **404 NOT_FOUND** (D-24). The client never supplies `customerId` on customer routes.

### 4.4 Customer-visible vs admin-only data
| Data | Customer | Admin |
|---|---|---|
| Score, classification, status, rule names | yes | yes |
| Per-rule `customerSummary` (plain language, no thresholds) | yes | yes |
| Per-rule `reason`/`evidence` (contain limits/baselines), `configSnapshot`, `rawScore` | **no** | yes |
| Alert investigation status | yes | yes |
| Investigation notes, findings, history, case record | **no** | yes |

### 4.5 Admin bootstrap
`AdminBootstrapRunner` (ApplicationRunner): if no `ADMIN` exists and `APP_BOOTSTRAP_ADMIN_EMAIL`/`PASSWORD`/`NAME` are present and valid → create; audit `ADMIN_BOOTSTRAPPED`; never log the password. Otherwise warn once.

### 4.6 Login throttling (P1)
Columns `users.failed_login_attempts`, `users.locked_until`. 5 consecutive failures → `locked_until = now + 15 min`; while locked → 429 `ACCOUNT_LOCKED` (without revealing whether the email exists, the same applies to unknown emails: respond 401 as normal for unknown users). Success resets the counter.

---

## 5. Database design (PostgreSQL 17, Flyway)

### 5.1 ER diagram
```mermaid
erDiagram
    USERS ||--o| CUSTOMER_PROFILES : "has (role CUSTOMER)"
    CUSTOMER_PROFILES ||--o{ TRANSACTIONS : makes
    TRANSACTIONS ||--|| RISK_ASSESSMENTS : "assessed by (immutable)"
    TRANSACTIONS ||--o| FRAUD_ALERTS : "raises (SUSPICIOUS/HIGH_RISK)"
    RISK_ASSESSMENTS ||--o| FRAUD_ALERTS : "basis of"
    FRAUD_ALERTS ||--o| FRAUD_CASES : "closed into"
    FRAUD_ALERTS ||--o{ INVESTIGATION_NOTES : has
    FRAUD_ALERTS ||--o{ INVESTIGATION_STATUS_HISTORY : has
    CUSTOMER_PROFILES ||--o{ NOTIFICATIONS : receives
    FRAUD_ALERTS ||--o{ NOTIFICATIONS : triggers
    USERS ||--o{ INVESTIGATION_NOTES : authors
    USERS ||--o{ AUDIT_LOGS : acts
    FRAUD_RULE_CONFIGURATIONS ||..o{ RISK_ASSESSMENTS : "snapshotted into"
```

### 5.2 Tables
Types: `uuid` PKs generated by the application (`UUID.randomUUID()`); enums stored as `varchar` with `CHECK`; all `timestamptz`.

**`users`** (migration V1)
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| name | varchar(100) | NOT NULL |
| email | varchar(254) | NOT NULL; **unique index on `lower(email)`** |
| password_hash | varchar(100) | NOT NULL |
| role | varchar(20) | NOT NULL, CHECK in (`CUSTOMER`,`ADMIN`) |
| enabled | boolean | NOT NULL DEFAULT true |
| failed_login_attempts | integer | NOT NULL DEFAULT 0 |
| locked_until | timestamptz | NULL |
| last_login_at | timestamptz | NULL |
| created_at, updated_at | timestamptz | NOT NULL DEFAULT now() |

**`customer_profiles`** (V1)
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK (this is the `customerId` used everywhere) |
| user_id | uuid | NOT NULL, UNIQUE, FK → users(id) |
| registered_location | varchar(100) | NOT NULL |
| created_at, updated_at | timestamptz | NOT NULL DEFAULT now() |

**`transactions`** (V2)
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| customer_id | uuid | NOT NULL, FK → customer_profiles(id) |
| amount | numeric(12,2) | NOT NULL, CHECK (amount > 0) |
| merchant_name | varchar(120) | NOT NULL |
| merchant_normalized | varchar(120) | NOT NULL |
| transaction_type | varchar(10) | NOT NULL, CHECK in (`UPI`,`CARD`) |
| location | varchar(100) | NOT NULL |
| location_normalized | varchar(100) | NOT NULL |
| transaction_timestamp | timestamptz | NOT NULL (server-assigned) |
| status | varchar(10) | NOT NULL, CHECK in (`APPROVED`,`FLAGGED`,`BLOCKED`) |
| risk_score | smallint | NOT NULL, CHECK between 0 and 100 |
| risk_classification | varchar(12) | NOT NULL, CHECK in (`NORMAL`,`SUSPICIOUS`,`HIGH_RISK`) |
| source | varchar(20) | NOT NULL, CHECK in (`MANUAL`,`AUTO_SIMULATION`,`FRAUD_SCENARIO`) |
| created_at | timestamptz | NOT NULL DEFAULT now() |

Indexes: `idx_txn_customer_ts (customer_id, transaction_timestamp DESC)` · `idx_txn_customer_status_ts (customer_id, status, transaction_timestamp DESC)` · `idx_txn_customer_merchant_ts (customer_id, merchant_normalized, transaction_timestamp DESC)` · `idx_txn_ts (transaction_timestamp DESC)` · `idx_txn_classification (risk_classification)` · `idx_txn_status (status)`.

**`risk_assessments`** (V2) — **immutable**
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| transaction_id | uuid | NOT NULL, **UNIQUE**, FK → transactions(id) |
| risk_score | smallint | NOT NULL, CHECK 0..100 |
| raw_score | integer | NOT NULL, CHECK ≥ 0 |
| classification | varchar(12) | NOT NULL (same CHECK as above) |
| triggered_rules | jsonb | NOT NULL DEFAULT `[]` |
| explanation | text | NOT NULL |
| config_snapshot | jsonb | NOT NULL |
| assessed_at | timestamptz | NOT NULL |

`triggered_rules` element: `{"ruleCode":"HIGH_VALUE","ruleName":"High-value transaction","weight":30,"contribution":30,"reason":"Amount ₹75,000.00 exceeds the absolute limit ₹50,000.00.","customerSummary":"This amount is unusually high.","evidence":{"amount":"75000.00","absoluteLimit":"50000.00","basis":["ABSOLUTE_LIMIT"]}}`.
`config_snapshot`: `{"rules":{"HIGH_VALUE":{"enabled":true,"weight":30,"params":{…}},…},"thresholds":{"suspiciousMin":30,"highRiskMin":60}}`.

**`fraud_rule_configurations`** (V3) — seeded with PRD Appendix A
| Column | Type | Constraints |
|---|---|---|
| rule_code | varchar(40) | PK, CHECK in the 5 codes |
| enabled | boolean | NOT NULL DEFAULT true |
| weight | smallint | NOT NULL, CHECK between 0 and 100 |
| params | jsonb | NOT NULL |
| version | bigint | NOT NULL DEFAULT 0 (JPA `@Version`) |
| updated_by | uuid | NULL, FK → users(id) |
| updated_at | timestamptz | NOT NULL DEFAULT now() |

**`risk_classification_config`** (V3) — single row
| Column | Type | Constraints |
|---|---|---|
| id | smallint | PK, CHECK (id = 1) |
| suspicious_min | smallint | NOT NULL |
| high_risk_min | smallint | NOT NULL; CHECK (1 ≤ suspicious_min AND suspicious_min < high_risk_min AND high_risk_min ≤ 100) |
| version | bigint | NOT NULL DEFAULT 0 |
| updated_by | uuid | NULL, FK → users(id) |
| updated_at | timestamptz | NOT NULL DEFAULT now() |

**`fraud_alerts`** (V4)
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| transaction_id | uuid | NOT NULL, **UNIQUE**, FK |
| customer_id | uuid | NOT NULL, FK |
| risk_assessment_id | uuid | NOT NULL, FK |
| risk_score | smallint | NOT NULL (immutable copy) |
| risk_classification | varchar(12) | NOT NULL, CHECK in (`SUSPICIOUS`,`HIGH_RISK`) |
| severity | varchar(10) | NOT NULL, CHECK in (`STANDARD`,`URGENT`) |
| investigation_status | varchar(20) | NOT NULL DEFAULT `UNDER_INVESTIGATION`, CHECK in (`UNDER_INVESTIGATION`,`CONFIRMED_FRAUD`,`FALSE_POSITIVE`) |
| created_at, updated_at | timestamptz | NOT NULL |

Indexes: `(investigation_status, created_at DESC)`, `(customer_id, created_at DESC)`, `(created_at DESC)`.

**`fraud_cases`** (V4)
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| case_number | bigint | GENERATED ALWAYS AS IDENTITY, UNIQUE (display `FC-000001`) |
| alert_id | uuid | NOT NULL, UNIQUE, FK |
| transaction_id | uuid | NOT NULL, FK |
| customer_id | uuid | NOT NULL, FK |
| status | varchar(20) | NOT NULL (same enum/CHECK as alert investigation status) |
| final_findings | text | NOT NULL |
| decided_by | uuid | NOT NULL, FK → users(id) |
| decided_at | timestamptz | NOT NULL |
| created_at, updated_at | timestamptz | NOT NULL |

Index: `(status, decided_at DESC)`.

**`investigation_notes`** (V4) — append-only: `id uuid PK`, `alert_id uuid FK NOT NULL`, `author_id uuid FK users NOT NULL`, `note text NOT NULL CHECK (char_length(note) BETWEEN 1 AND 2000)`, `created_at timestamptz NOT NULL`. Index `(alert_id, created_at)`.

**`investigation_status_history`** (V4) — append-only: `id uuid PK`, `alert_id uuid FK NOT NULL`, `from_status varchar(20) NULL`, `to_status varchar(20) NOT NULL`, `changed_by uuid FK users NULL` (NULL = system, used for the initial row), `comment text NULL`, `changed_at timestamptz NOT NULL`. Index `(alert_id, changed_at)`.

**`notifications`** (V4): `id uuid PK`, `customer_id uuid FK NOT NULL`, `alert_id uuid FK NOT NULL`, `transaction_id uuid FK NOT NULL`, `type varchar(30) NOT NULL CHECK in ('ALERT_SUSPICIOUS','ALERT_HIGH_RISK')`, `title varchar(150) NOT NULL`, `message varchar(500) NOT NULL`, `is_read boolean NOT NULL DEFAULT false`, `created_at timestamptz NOT NULL`, `read_at timestamptz NULL`. Index `(customer_id, is_read, created_at DESC)`.

**`audit_logs`** (V5) — append-only: `id bigint GENERATED ALWAYS AS IDENTITY PK`, `actor_user_id uuid NULL FK`, `actor_email varchar(254) NULL`, `actor_role varchar(20) NULL`, `action varchar(60) NOT NULL`, `entity_type varchar(40) NULL`, `entity_id varchar(64) NULL`, `details jsonb NULL`, `created_at timestamptz NOT NULL DEFAULT now()`. Indexes `(created_at DESC)`, `(actor_user_id, created_at DESC)`, `(action, created_at DESC)`.

### 5.3 Migrations (source of truth `database/migrations/`, D-11)
| File | Content |
|---|---|
| `V1__create_users_and_customer_profiles.sql` | `users`, `customer_profiles`, unique `lower(email)` index |
| `V2__create_transactions_and_risk_assessments.sql` | `transactions`, `risk_assessments`, indexes |
| `V3__create_rule_configuration_and_seed.sql` | `fraud_rule_configurations`, `risk_classification_config`, seed per PRD Appendix A |
| `V4__create_alerts_cases_investigation_notifications.sql` | `fraud_alerts`, `fraud_cases`, `investigation_notes`, `investigation_status_history`, `notifications` |
| `V5__create_audit_logs.sql` | `audit_logs` |
Never edit an applied migration; add `V6+` (T6-017 may add one for index tuning).

### 5.4 Seed values (V3) — must equal PRD Appendix A exactly
```json
HIGH_VALUE        enabled weight 30  {"absoluteLimit":50000.00,"customerMaxFactor":1.5,"minHistoryCount":5,"historyWindowDays":90}
REPEATED_TXN      enabled weight 25  {"repeatCount":3,"windowSeconds":300,"amountTolerancePercent":0.0}
UNUSUAL_SPENDING  enabled weight 20  {"deviationMultiplier":3.0,"minHistoryCount":5,"baselineWindowDays":90,"baselineMaxSamples":100,"fallbackThreshold":20000.00}
UNUSUAL_LOCATION  enabled weight 15  {"lookbackDays":180}
HIGH_FREQUENCY    enabled weight 10  {"maxTransactions":5,"windowSeconds":600}
risk_classification_config: id=1, suspicious_min=30, high_risk_min=60
```

---

## 6. Fraud detection engine design

### 6.1 Rule SPI
```
interface FraudRule { RuleCode code(); RuleResult evaluate(RuleContext ctx); }
record RuleContext(CandidateTransaction tx, CustomerSnapshot customer, ConfigSnapshot config, TransactionHistoryPort history, Instant now)
record RuleResult(RuleCode code, boolean triggered, String reason, String customerSummary, Map<String,Object> evidence)
interface TransactionHistoryPort {
  int countSince(UUID customerId, Instant since);                       // all statuses
  List<HistoryEntry> entriesSince(UUID customerId, Instant since);      // all statuses; amount, merchantNormalized, timestamp
  List<BigDecimal> approvedAmounts(UUID customerId, Instant since, int limit); // newest first
  Optional<BigDecimal> maxApprovedAmount(UUID customerId, Instant since);
  int countApproved(UUID customerId, Instant since);
  Set<String> approvedLocations(UUID customerId, Instant since);       // normalized
}
```
`FraudRuleEngine` collects all Spring beans implementing `FraudRule`, evaluates enabled ones in the fixed order, and never changes when a rule is added (new `@Component` + new `RuleCode` + seed row).

### 6.2 HIGH_VALUE
```
abs  = amount > absoluteLimit
cust = historyCount(approved, historyWindowDays) >= minHistoryCount
       AND amount > customerMaxFactor * maxApprovedAmount(historyWindowDays)
triggered = abs OR cust
evidence: {amount, absoluteLimit, basis:[ABSOLUTE_LIMIT?, CUSTOMER_HISTORY?], customerMax?, historyCount}
reason: "Amount ₹X exceeds the absolute limit ₹L." / "Amount ₹X exceeds 1.5× the customer's largest approved amount ₹M." (both when both)
```

### 6.3 REPEATED_TXN
```
since = now - windowSeconds                  // inclusive: entry.timestamp >= since
matches = entries(all statuses, >= since) where merchantNormalized == cand.merchantNormalized
          AND |entry.amount - cand.amount| <= cand.amount * amountTolerancePercent/100
count = matches.size + 1                      // includes current
triggered = count >= repeatCount
```

### 6.4 UNUSUAL_SPENDING
```
amounts = approvedAmounts(since = now - baselineWindowDays, limit = baselineMaxSamples)
if amounts.size >= minHistoryCount:
    median = sorted-middle (average of two middle values when even, scale 2, HALF_UP)
    triggered = amount > median * deviationMultiplier        // evidence basis: MEDIAN
else:
    triggered = amount > fallbackThreshold                   // evidence basis: FALLBACK (insufficient history)
```

### 6.5 UNUSUAL_LOCATION
```
known = {customer.registeredLocationNormalized} ∪ approvedLocations(since = now - lookbackDays)
triggered = cand.locationNormalized ∉ known
```

### 6.6 HIGH_FREQUENCY
```
since = now - windowSeconds                  // inclusive
count = countSince(customer, since) + 1       // all statuses, includes current
triggered = count > maxTransactions
```

### 6.7 Scoring, classification, status, explanation
```
rawScore  = Σ weight(rule) for rules with triggered == true AND enabled      (disabled rules never score)
riskScore = min(100, rawScore)
classification = riskScore < suspiciousMin ? NORMAL : riskScore < highRiskMin ? SUSPICIOUS : HIGH_RISK
status = NORMAL→APPROVED | SUSPICIOUS→FLAGGED | HIGH_RISK→BLOCKED
```
`contribution` per triggered rule = its weight. If `rawScore > 100`, the explanation notes "capped at 100".
**Explanation text** is deterministic: `"Risk score {riskScore}/100 ({CLASSIFICATION}); status {STATUS}. Triggered rules: {name} (+{w}): {reason}; … No rules triggered. | Note: this score is a rule-based indicator, not a probability of fraud."`

**Customer summaries (constants):** HIGH_VALUE "This amount is unusually high." · REPEATED_TXN "Similar payments to the same merchant were made repeatedly in a short time." · UNUSUAL_SPENDING "This amount is much higher than your usual spending." · UNUSUAL_LOCATION "This payment came from a location you haven't used before." · HIGH_FREQUENCY "You made many payments in a short time."

### 6.8 Configuration validation (`RuleConfigValidator`)
| Rule | Parameter ranges (all required; unknown keys rejected with 400 field error) |
|---|---|
| all | `weight` integer 0–100; `enabled` boolean |
| HIGH_VALUE | `absoluteLimit` 1–10,000,000.00; `customerMaxFactor` 1.0–100.0; `minHistoryCount` 1–100; `historyWindowDays` 1–365 |
| REPEATED_TXN | `repeatCount` 2–20; `windowSeconds` 10–86,400; `amountTolerancePercent` 0.0–50.0 |
| UNUSUAL_SPENDING | `deviationMultiplier` 1.0–100.0; `minHistoryCount` 1–100; `baselineWindowDays` 1–365; `baselineMaxSamples` 5–1,000 (≥ `minHistoryCount`); `fallbackThreshold` 1–10,000,000.00 |
| UNUSUAL_LOCATION | `lookbackDays` 1–730 |
| HIGH_FREQUENCY | `maxTransactions` 1–100; `windowSeconds` 10–86,400 |
| thresholds | integers; `1 ≤ suspiciousMin < highRiskMin ≤ 100` |
Weight sum may exceed 100 (the cap applies, D-17); the API returns a `warnings` entry when the sum of **enabled** weights ≠ 100. Version mismatch → 409 `CONFIG_VERSION_CONFLICT`.

---

## 7. Simulation design

### 7.1 Limits (`app.simulation.*`, defaults)
`maxAutoCount` 50 · `defaultCount` 10 · `minIntervalSeconds` 1 · `maxIntervalSeconds` 60 · `defaultIntervalSeconds` 5 · `maxConcurrentRuns` 20 · `maxScenarioTransactions` 12 · `maxSimulatedPerCustomer` 1000 · `randomSeed` (optional, tests).

### 7.2 Source tagging
`MANUAL`, `AUTO_SIMULATION`, `FRAUD_SCENARIO` are stored in `transactions.source`. The per-customer cap counts non-`MANUAL` rows.

### 7.3 Synthetic data (`SyntheticTransactionGenerator`)
Merchants (22): Grocery Mart, Metro Fuel Station, Quick Bites Cafe, City Cab Services, Online Bazaar, Pharmacy Plus, Electro World, Book Haven, Fashion Street, Movie Palace, Mobile Recharge Hub, Utility Bill Pay, Fresh Veg Market, Gadget Galaxy, Travel Express, Home Decor Hub, Fitness First Gym, Pet Supplies Co, Coffee Corner, Digital Subscriptions Ltd, Jewel Palace, Stationery Depot. Amount: log-uniform ₹50–₹5,000, 2 decimals. Type: 60 % UPI / 40 % CARD. Location: 90 % registered or known, 10 % random from the allowed list. Seedable `Random` for tests. No real data.

### 7.4 Automatic runs (`AutoSimulationService`)
* In-memory `ConcurrentHashMap<customerId, Run>`; scheduler = `ThreadPoolTaskScheduler` sized `maxConcurrentRuns`, daemon threads, `@PreDestroy` cancels all.
* `start(customer, count, intervalSeconds)`: validate bounds; reject if a run is active (409 `SIMULATION_ALREADY_RUNNING`), system-wide active ≥ max (409 `SIMULATION_CAPACITY_REACHED`), or customer cap would be exceeded (409 `SIMULATION_CAP_REACHED`). Schedules a fixed-delay task generating one transaction per tick through `TransactionProcessingService`; stops after `count`.
* States: `IDLE` → `RUNNING` → `COMPLETED` | `STOPPED`. Status payload: `{state, requested, generated, intervalSeconds, startedAt, finishedAt, lastError}`. Errors stop the run and are stored in `lastError`.
* Stops when: finished, `stop` called, customer disabled, cap reached, shutdown.

### 7.5 Fraud scenarios (`FraudScenarioService`)
All scenario transactions use source `FRAUD_SCENARIO` and the normal pipeline. Amounts derive from the **current** configuration. Every response reports `expectedRules` vs `triggeredRules` (union over the scenario) and `expectedRulesTriggered`.

| Code | Name | Generation | Expected rules | Typical outcome at defaults |
|---|---|---|---|---|
| `HIGH_VALUE` | High-value payment | 1 txn, amount = `absoluteLimit` × 1.2, familiar location | HIGH_VALUE | also UNUSUAL_SPENDING → 50 Suspicious |
| `REPEATED` | Repeated payments | `repeatCount` txns: same merchant, same amount (₹499.00), familiar location | REPEATED_TXN | 25 Normal (then Approved) |
| `UNUSUAL_SPENDING` | Spending spike | If approved history < `minHistoryCount`, first seed the missing normal transactions (distinct merchants/amounts ₹200–₹800, familiar location). Then 1 txn with amount = median × multiplier × 1.2, capped just below `absoluteLimit` | UNUSUAL_SPENDING | 20 Normal |
| `UNUSUAL_LOCATION` | New location | 1 txn, normal amount (₹300), location not in known set | UNUSUAL_LOCATION | 15 Normal |
| `HIGH_FREQUENCY` | Burst of payments | `maxTransactions + 1` txns, distinct merchants and amounts, familiar location | HIGH_FREQUENCY | 10 Normal |
| `COMBO_VALUE_LOCATION` | High value + new location | amount = limit × 1.2 at unknown location | HIGH_VALUE, UNUSUAL_LOCATION | 65 High-risk / Blocked (adds UNUSUAL_SPENDING) |
| `COMBO_REPEAT_FREQUENCY` | Repeated burst | `max(repeatCount, maxTransactions+1)` identical txns (₹499.00) | REPEATED_TXN, HIGH_FREQUENCY | 35 Suspicious |
| `COMBO_ALL` | Everything at once | `max(repeatCount, maxTransactions+1)` txns of amount = limit × 1.2, unknown location | all five | 100 High-risk / Blocked (final txn) |

Guards: total transactions ≤ `maxScenarioTransactions`; customer cap respected; **`SCENARIO_NOT_READY` (409)** if seeding/burst would collide with the customer's recent activity so that the intended result cannot be produced (e.g., existing transactions in the frequency window would push earlier seed transactions over the limit) — the message includes seconds to wait. Because a rule may be disabled or reconfigured, `expectedRulesTriggered` can legitimately be `false`; this is reported, not hidden.

---

## 8. Alerts, investigation, cases, notifications

### 8.1 Alert generation
Inside the pipeline (step 11). Classification SUSPICIOUS → severity `STANDARD`; HIGH_RISK → `URGENT`. Insert initial `investigation_status_history` row `(from NULL → UNDER_INVESTIGATION, changed_by NULL, comment "Alert created by system")`.

### 8.2 Investigation state machine
```
UNDER_INVESTIGATION ──(findings required)──► CONFIRMED_FRAUD
UNDER_INVESTIGATION ──(findings required)──► FALSE_POSITIVE
CONFIRMED_FRAUD     ──(reason required)────► UNDER_INVESTIGATION   (reopen)
FALSE_POSITIVE      ──(reason required)────► UNDER_INVESTIGATION   (reopen)
anything else → 409 INVALID_STATUS_TRANSITION
```
`InvestigationService.changeStatus(alertId, adminId, newStatus, findings|reason)` in one transaction: validate transition and text → update `fraud_alerts.investigation_status` → insert history row → create/mirror `fraud_cases` → audit `ALERT_STATUS_CHANGED`.
**Invariants:** `risk_assessments`, `transactions.status/risk_*` and the alert's score/classification are **never modified** by investigation; a FALSE_POSITIVE does not change a BLOCKED transaction (D-07).

### 8.3 Fraud cases
Created at the first transition into a final status (`status`, `final_findings`, `decided_by`, `decided_at` set). Later transitions update the same row: final → set findings/decider/time of the new decision; reopen → status `UNDER_INVESTIGATION` (previous findings retained until the next decision; history table keeps every decision). The Fraud Cases page lists all cases with filter `status` (default shows CONFIRMED_FRAUD and FALSE_POSITIVE).

### 8.4 Notifications
| Classification | Type | Title | Message |
|---|---|---|---|
| SUSPICIOUS | `ALERT_SUSPICIOUS` | "Transaction flagged for review" | "Your payment of ₹{amount} to {merchant} was flagged for review." |
| HIGH_RISK | `ALERT_HIGH_RISK` | "Transaction blocked" | "Your payment of ₹{amount} to {merchant} was blocked as high risk." |
Amounts are formatted with two decimals and the rupee sign. Notifications never include rule thresholds.

---

## 9. Audit design

| Action | Actor | Entity | Details (no secrets) |
|---|---|---|---|
| `USER_REGISTERED` | system/user | USER | email |
| `LOGIN_SUCCESS` / `LOGIN_FAILURE` | user / anonymous | USER | email attempted (failure written in a separate transaction) |
| `ACCOUNT_LOCKED` | system | USER | email, lockedUntil |
| `ADMIN_BOOTSTRAPPED` | system | USER | email |
| `ALERT_CREATED` | system | ALERT | transactionId, score, classification |
| `ALERT_NOTE_ADDED` | admin | ALERT | noteId |
| `ALERT_STATUS_CHANGED` | admin | ALERT | from, to |
| `RULE_CONFIG_UPDATED` | admin | RULE | before, after |
| `CLASSIFICATION_THRESHOLDS_UPDATED` | admin | THRESHOLDS | before, after |
| `CUSTOMER_STATUS_CHANGED` | admin | CUSTOMER | enabled before/after |
| `SIMULATION_STARTED` / `SIMULATION_STOPPED` | customer | CUSTOMER | count, intervalSeconds / generated |
| `SCENARIO_RUN` | customer | CUSTOMER | scenarioCode, transactions |
Audit rows are append-only (no update/delete code paths, no endpoints). Details are sanitized: never passwords, hashes, tokens or secrets.

---

## 10. REST API specification

### 10.1 Conventions
* Base path `/api/v1`. JSON UTF-8. Auth header `Authorization: Bearer <jwt>`.
* **Pagination** query: `page` (0-based, default 0), `size` (default 20, max 100), `sort` (`field,asc|desc`, whitelisted per endpoint). Response: `{"content":[…],"page":0,"size":20,"totalElements":134,"totalPages":7}`.
* **Dates** in filters: ISO-8601 instants (`from`, `to` inclusive).
* **Errors** (RFC 7807 `application/problem+json`):
```json
{"type":"https://fraud-detection.local/errors/validation-error","title":"Validation failed","status":400,"code":"VALIDATION_ERROR","detail":"One or more fields are invalid.","instance":"/api/v1/auth/register","timestamp":"2026-12-04T09:15:30Z","requestId":"3f2a…","errors":[{"field":"password","message":"must contain at least one digit"}]}
```
| HTTP | `code` | Meaning |
|---|---|---|
| 400 | `VALIDATION_ERROR`, `MALFORMED_REQUEST` | invalid body/params |
| 401 | `UNAUTHENTICATED`, `INVALID_CREDENTIALS` | missing/invalid token, bad login |
| 403 | `FORBIDDEN` | role not allowed |
| 404 | `NOT_FOUND` | missing or not owned |
| 409 | `EMAIL_ALREADY_REGISTERED`, `CONFIG_VERSION_CONFLICT`, `INVALID_STATUS_TRANSITION`, `SIMULATION_ALREADY_RUNNING`, `SIMULATION_CAPACITY_REACHED`, `SIMULATION_CAP_REACHED`, `SCENARIO_NOT_READY` | state conflicts |
| 429 | `ACCOUNT_LOCKED` | login throttling (P1) |
| 500 | `INTERNAL_ERROR` | no stack trace in body |
| 503 | `PROCESSING_BUSY` | customer lock timeout |

### 10.2 Shared payloads
**RiskAssessmentView** (admin): `{riskScore, rawScore, classification, explanation, triggeredRules:[{ruleCode,ruleName,weight,contribution,reason,customerSummary,evidence}], assessedAt, configSnapshot}`.
**RiskAssessmentView** (customer): `{riskScore, classification, triggeredRules:[{ruleCode,ruleName,customerSummary}], assessedAt}`.
**TransactionResponse**: `{id, customerId, customerName*, amount, currency:"INR", merchantName, transactionType, location, transactionTimestamp, status, riskScore, riskClassification, source}` (`customerName` admin only).
**TransactionDetailResponse**: `TransactionResponse` + `{riskAssessment: RiskAssessmentView, alertId|null}`.
Rule names: HIGH_VALUE "High-value transaction", REPEATED_TXN "Repeated transactions", UNUSUAL_SPENDING "Unusual spending pattern", UNUSUAL_LOCATION "Unusual location", HIGH_FREQUENCY "Abnormal transaction frequency".

### 10.3 Public and auth
| # | Method & path | Auth | Request | Success | Errors |
|---|---|---|---|---|---|
| A1 | `POST /auth/register` | public | `{name,email,password,registeredLocation}` | 201 `{id,name,email,role:"CUSTOMER"}` | 400, 409 `EMAIL_ALREADY_REGISTERED` |
| A2 | `POST /auth/login` | public | `{email,password}` | 200 `{accessToken,tokenType:"Bearer",expiresIn:3600,user:{id,name,email,role}}` | 400, 401 `INVALID_CREDENTIALS`, 429 |
| A3 | `GET /auth/me` | any | — | 200 `{id,name,email,role,customerId|null}` | 401 |
| A4 | `GET /reference/locations` | public | — | 200 `{"locations":["Chennai",…]}` | — |
| A5 | `GET /actuator/health` (outside `/api/v1`) | public | — | 200 `{"status":"UP"}` | — |

### 10.4 Customer endpoints (`ROLE_CUSTOMER`, prefix `/customer`)
| # | Method & path | Request / params | Success |
|---|---|---|---|
| C1 | `GET /profile` | — | `{customerId,name,email,registeredLocation,memberSince}` |
| C2 | `GET /overview` | — | `{totals:{total,approved,flagged,blocked},riskDistribution:[{classification,count}],totalApprovedAmount,trend:[{date,count,amount}] (last 14 days),recentTransactions:[TransactionResponse ×5],unreadNotifications,openAlerts}` |
| C3 | `GET /transactions` | `status,riskClassification,transactionType,from,to,page,size,sort` (`transactionTimestamp`,`amount`,`riskScore`) | `PageResponse<TransactionResponse>` |
| C4 | `GET /transactions/{transactionId}` | — | `TransactionDetailResponse` (customer view); 404 if not owned |
| C5 | `POST /transactions` | `{amount,merchantName,transactionType,location}` | **201** `TransactionDetailResponse` |
| C6 | `GET /alerts` | `investigationStatus,page,size` | `PageResponse<{id,transactionId,riskScore,riskClassification,severity,investigationStatus,createdAt,transaction:{amount,merchantName,transactionTimestamp,status}}>` |
| C7 | `GET /alerts/{alertId}` | — | alert item + `riskAssessment` (customer view); 404 if not owned |
| C8 | `GET /notifications` | `unreadOnly,page,size` | `PageResponse<{id,type,title,message,transactionId,alertId,read,createdAt}>` |
| C9 | `POST /notifications/{id}/read` | — | 204 |
| C10 | `POST /notifications/read-all` | — | 204 |
| C11 | `GET /simulator/limits` | — | `{maxAutoCount,minIntervalSeconds,maxIntervalSeconds,defaultCount,defaultIntervalSeconds,maxScenarioTransactions,simulatedCap,simulatedUsed}` |
| C12 | `POST /simulator/auto/start` | `{count,intervalSeconds}` | **202** status payload |
| C13 | `POST /simulator/auto/stop` | — | 200 status payload |
| C14 | `GET /simulator/auto/status` | — | `{state,requested,generated,intervalSeconds,startedAt,finishedAt,lastError}` |
| C15 | `GET /simulator/scenarios` | — | `[{code,name,description,expectedRules:[…]}]` |
| C16 | `POST /simulator/scenarios/{scenarioCode}/run` | — | 200 `{scenarioCode,transactions:[TransactionResponse…],expectedRules,triggeredRules,expectedRulesTriggered,notes}`; 409 `SCENARIO_NOT_READY`/`SIMULATION_CAP_REACHED` |

### 10.5 Admin endpoints (`ROLE_ADMIN`, prefix `/admin`)
| # | Method & path | Request / params | Success |
|---|---|---|---|
| D1 | `GET /analytics/summary` | optional `from,to` | `{totalTransactions,approved,flagged,blocked,normal,suspicious,highRisk,openAlerts,confirmedFraud,falsePositive}` |
| D2 | `GET /analytics/risk-distribution` | optional `from,to` | `[{classification,count}]` |
| D3 | `GET /analytics/trend` | `days` (1–90, default 14) | `[{date,total,normal,suspicious,highRisk}]` (`app.analytics.timezone`, default `Asia/Kolkata`) |
| D4 | `GET /transactions` | `q,status,riskClassification,transactionType,customerId,from,to,page,size,sort` | `PageResponse<TransactionResponse>` |
| D5 | `GET /transactions/{id}` | — | `TransactionDetailResponse` (admin view) |
| D6 | `GET /alerts` | `investigationStatus,riskClassification,customerId,from,to,page,size,sort` (`createdAt`,`riskScore`) | `PageResponse<AlertListItem>` = `{id,transactionId,customerId,customerName,riskScore,riskClassification,severity,investigationStatus,createdAt}` |
| D7 | `GET /alerts/{alertId}` | — | `{alert:{…},transaction:TransactionDetailResponse,customer:{id,name,email,registeredLocation,totalTransactions},notes:[{id,author:{id,name},note,createdAt}],statusHistory:[{fromStatus,toStatus,changedBy:{id,name}|null,comment,changedAt}],case:{id,caseNumber,status,finalFindings,decidedBy,decidedAt}|null}` |
| D8 | `POST /alerts/{alertId}/notes` | `{note}` (1–2000) | 201 note |
| D9 | `POST /alerts/{alertId}/status` | `{status,findings?,reason?}` | 200 updated alert detail (D7 shape); 409 `INVALID_STATUS_TRANSITION` |
| D10 | `GET /fraud-cases` | `status,from,to,page,size` | `PageResponse<{id,caseNumber,alertId,transactionId,customerId,customerName,status,decidedBy,decidedAt}>` |
| D11 | `GET /fraud-cases/{caseId}` | — | case + alert + transaction + notes + statusHistory |
| D12 | `GET /customers` | `q,enabled,page,size,sort` | `PageResponse<{id,name,email,registeredLocation,enabled,createdAt,transactionCount,alertCount}>` |
| D13 | `GET /customers/{customerId}` | — | item + `{lastLoginAt,stats:{byClassification:{normal,suspicious,highRisk},byStatus:{approved,flagged,blocked},totalApprovedAmount}}` |
| D14 | `GET /customers/{customerId}/transactions` | same filters as C3 | `PageResponse<TransactionResponse>` |
| D15 *(P1)* | `PATCH /customers/{customerId}/status` | `{enabled}` | 200 customer item |
| D16 | `GET /rules` | — | `{rules:[{ruleCode,name,description,enabled,weight,params,version,updatedAt,updatedBy}],classificationThresholds:{suspiciousMin,highRiskMin,version,updatedAt,updatedBy},weightSum,warnings:[]}` |
| D17 | `PUT /rules/{ruleCode}` | `{enabled,weight,params,version}` | 200 rule + `warnings`; 400 field errors; 409 `CONFIG_VERSION_CONFLICT` |
| D18 | `PUT /classification-thresholds` | `{suspiciousMin,highRiskMin,version}` | 200 thresholds; 400; 409 |
| D19 | `GET /audit-logs` | `actor` (email contains),`action,entityType,from,to,page,size` | `PageResponse<{id,actorUserId,actorEmail,actorRole,action,entityType,entityId,details,createdAt}>` |

### 10.6 Authorization matrix (tested by T4-017)
Every endpoint × {anonymous, customer A, customer B, admin}: public endpoints → 200 for all; `/customer/**` → anonymous 401, admin 403, A 200 own data, B 404 on A's ids; `/admin/**` → anonymous 401, customers 403, admin 200.

### 10.7 Example: manual transaction response (admin view)
```json
{"id":"b1a0…","customerId":"7c3e…","customerName":"Asha R","amount":75000.00,"currency":"INR","merchantName":"Jewel Palace","transactionType":"CARD","location":"Dubai","transactionTimestamp":"2026-12-04T09:15:30.123Z","status":"BLOCKED","riskScore":65,"riskClassification":"HIGH_RISK","source":"MANUAL",
 "riskAssessment":{"riskScore":65,"rawScore":65,"classification":"HIGH_RISK","explanation":"Risk score 65/100 (HIGH_RISK); status BLOCKED. Triggered rules: High-value transaction (+30): …; Unusual spending pattern (+20): …; Unusual location (+15): …. Note: this score is a rule-based indicator, not a probability of fraud.","triggeredRules":[{"ruleCode":"HIGH_VALUE","ruleName":"High-value transaction","weight":30,"contribution":30,"reason":"…","customerSummary":"This amount is unusually high.","evidence":{"basis":["ABSOLUTE_LIMIT"]}}],"assessedAt":"2026-12-04T09:15:30.140Z","configSnapshot":{"rules":{},"thresholds":{"suspiciousMin":30,"highRiskMin":60}}},"alertId":"e9d4…"}
```

---

## 11. Frontend design

### 11.1 Stack and structure (D-02)
React 19 + TypeScript (strict) + Vite · React Router · TanStack Query (server state) · Axios · Tailwind CSS · Recharts · lucide-react icons. No other UI libraries without approval.
```
frontend/src/
 ├── api/        axios client, *.api.ts per module, query keys
 ├── auth/       AuthContext, token storage, RequireRole
 ├── components/ ui/ (Button, Input, Select, Card, Badge, Table, Pagination, Modal, Drawer, Toast, Skeleton, EmptyState, ErrorState, StatCard), charts/
 ├── layouts/    CustomerLayout, AdminLayout, AuthLayout
 ├── pages/      auth/, customer/, admin/
 ├── hooks/ types/ utils/ (formatters: INR via Intl en-IN, dates)
 └── styles/     tokens.css (CSS variables), tailwind entry
```
Env: `VITE_API_BASE_URL` (dev: empty string using Vite proxy `/api` → `http://localhost:8080`).

### 11.2 Routes
| Route | Role | Page |
|---|---|---|
| `/login`, `/register` | public | Auth screens |
| `/customer` | CUSTOMER | Personal Overview |
| `/customer/transactions` | CUSTOMER | My Transactions |
| `/customer/alerts` | CUSTOMER | My Alerts |
| `/customer/simulator` | CUSTOMER | Transaction Simulator |
| `/customer/profile` | CUSTOMER | My Profile |
| `/admin` | ADMIN | Overview |
| `/admin/transactions` | ADMIN | Transactions |
| `/admin/alerts`, `/admin/alerts/:alertId` | ADMIN | Fraud Alerts, Alert detail/investigation |
| `/admin/customers`, `/admin/customers/:customerId` | ADMIN | Customers, Customer detail |
| `/admin/rules` | ADMIN | Detection Rules |
| `/admin/cases`, `/admin/cases/:caseId` | ADMIN | Fraud Cases, Case detail |
| `/admin/audit-logs` | ADMIN | Audit Logs |
| `/403`, `*` | — | Forbidden, Not found |
After login: CUSTOMER → `/customer`, ADMIN → `/admin`. A role mismatch redirects to `/403`. A 401 response clears the token and redirects to `/login`.

### 11.3 Design system
**Colours (hex):** Primary `#1D4ED8` (hover `#1E40AF`); Primary-soft `#DBEAFE`; Background `#F8FAFC`; Surface `#FFFFFF`; Border `#E2E8F0`; Text `#0F172A`; Text-muted `#475569`. Semantic — Normal/Approved `#15803D` on `#DCFCE7`; Suspicious/Flagged `#B45309` on `#FEF3C7`; High-risk/Blocked `#B91C1C` on `#FEE2E2`; Info `#0369A1` on `#E0F2FE`. All text/background pairs ≥ 4.5:1.
**Typography:** `Inter, system-ui, -apple-system, "Segoe UI", sans-serif`; scale 12/14 (base)/16/20/24/30 px; weights 400/500/600; tabular numerals for money.
**Spacing:** 4 px base unit (4, 8, 12, 16, 24, 32, 48). **Radius** 8 px (cards 12 px). **Elevation:** one subtle card shadow.
**Breakpoints:** 360 (mobile min), 768 (tablet), 1024 (desktop, sidebar visible), 1280 (wide). Below 1024 the sidebar becomes a slide-over menu; tables become horizontally scrollable or stacked cards.
**Badges:** `RiskBadge` (NORMAL/SUSPICIOUS/HIGH_RISK) and `StatusBadge` (APPROVED/FLAGGED/BLOCKED) always show icon + text. Severity URGENT uses a distinct icon + "Urgent" label.
**Buttons:** primary, secondary, danger, ghost; states default/hover/focus-visible (2 px ring)/disabled/loading (spinner, disabled). **Inputs:** label above, helper text, inline error with `aria-describedby`, `aria-invalid`.
**Motion:** 150 ms ease for hover/focus, skeleton shimmer for loading, toast slide-in; all disabled under `prefers-reduced-motion`.
**Accessibility:** WCAG 2.1 AA target; semantic landmarks; visible focus; keyboard operable tables/modals (focus trap, Esc closes); `aria-live="polite"` for toasts; charts have text summaries/tables. **Risk wording:** UI always labels the number as "Risk score (rule-based indicator)" with a tooltip "Not a probability of fraud" (FR-RSK-05).

### 11.4 Screen specifications
Every data screen has **loading** (skeleton), **empty** (message + hint) and **error** (message + Retry) states; mutating actions show a toast and disable the trigger while pending.

**Customer**
| Screen | Components & behaviour |
|---|---|
| Login / Register | Centered card; register includes registered-location select from A4; password hint; inline server errors (409 email taken). |
| Personal Overview | 4 StatCards (Total, Approved, Flagged, Blocked); risk-distribution donut; 14-day spend/count line chart; recent 5 transactions table; badges for unread notifications/open alerts. |
| My Transactions | Filter bar (status, classification, type, date range); table (date, merchant, amount, type, location, RiskBadge, StatusBadge); pagination; row opens a Drawer with the customer-view risk explanation (`customerSummary` list), score and alert link. |
| My Alerts | List of alert cards (severity, score, classification, status, transaction summary); click opens detail drawer (C7). |
| Simulator | Three panels: **Manual** form (amount, merchant, type, location select) → shows result card (status, score, rules) after submit; **Automatic** (count, interval inputs bounded by C11 limits; Start/Stop; live status polled every 2 s while RUNNING); **Fraud scenarios** (catalogue cards with Run button; result shows expected vs triggered rules, the 409 `SCENARIO_NOT_READY` message with wait time). Banner: "Simulated transactions only." |
| My Profile | Read-only fields: name, email, registered location, member since. |
| Notification bell (layout) | Dropdown of latest notifications (C8), unread badge, mark-read on click, "Mark all read" (C10). |

**Admin**
| Screen | Components & behaviour |
|---|---|
| Overview | StatCards: Total, Normal, Suspicious, High-risk, Blocked, Open alerts; risk-distribution donut (D2); activity trend stacked bars (D3, days selector 7/14/30); Recent alerts table (D6 size 5) linking to detail. |
| Transactions | Search box `q`, filters (status, classification, type, date range), table with customer name, badges; detail Drawer with full admin explanation: score, raw score, per-rule reasons/evidence, config snapshot (collapsible). |
| Fraud Alerts | Filters (status, classification); table sorted newest first with severity icon; row → `/admin/alerts/:id`. |
| Alert detail | Header (score, classification, severity, status); transaction + rule breakdown; customer panel with link and **recent transaction history** (D14, last 10); notes timeline + add-note form; **Change status** panel (select, findings/reason textarea, confirm modal); status-history timeline; case card if present. Shows that the blocked status is unchanged by outcome. |
| Customers / detail | Search + enabled filter; table; detail with stats, transaction history table; Enable/Disable button with confirm modal (P1, T5-021). |
| Detection Rules | One card per rule: enabled switch, weight number input, parameter inputs with units and ranges, "Save" per card (sends `version`; 409 shows "Someone else changed this — reload"); weight-sum indicator with warning; classification thresholds card; inline server validation errors; shows `updatedBy/updatedAt`. |
| Fraud Cases / detail | Filters (status, date); table (case no., customer, status, decided by/at); detail with findings, notes, history, linked alert/transaction. |
| Audit Logs | Filters (actor, action, entity type, date range); table with expandable `details` JSON. |

---

## 12. Analytics definitions
* **Total transactions** = all rows; **Normal/Suspicious/High-risk** = by `risk_classification`; **Approved/Flagged/Blocked** = by `status` (Blocked count equals High-risk count under the default mapping, but is computed independently).
* **Open alerts** = alerts with `UNDER_INVESTIGATION`. **Confirmed fraud / False positive** = alerts with those statuses.
* **Trend**: daily buckets in `app.analytics.timezone` (default `Asia/Kolkata`) via `date_trunc('day', ts AT TIME ZONE tz)`; missing days returned with zeros.
* Customer overview uses the same definitions restricted to the caller's `customer_id`.

---

## 13. Configuration summary
All environment variables, profiles and ports are defined in [TECH_RULES.md §13](TECH_RULES.md). Application properties introduced here: `app.locations.allowed`, `app.simulation.*`, `app.analytics.timezone`, `app.security.bcrypt-strength`, `app.jwt.*`, `app.cors.allowed-origins`, `app.bootstrap-admin.*`.

---

## 14. Decision Log
All entries below were reviewed and **CONFIRMED** in `T0-002` (incorporating `T0-003` verification findings and `CD-001`–`CD-013`).

| ID | Decision | Rationale | Alternative | Status |
|---|---|---|---|---|
| D-01 | Spring Boot **4.1.3** (Java 21); Boot BOM provides JUnit Jupiter `6.0.3` (same Jupiter API as JUnit 5) — accepted without overriding the BOM (CD-013) | 3.5 reached end of OSS support on 2026-06-30; 4.0 OSS support ends 2026-12-31; keeps `spring-boot-starter-test` aligned | Spring Boot 3.5.x (EOL) | CONFIRMED |
| D-02 | Frontend in **TypeScript** | Types mirror API DTOs, fewer agent errors | Plain JavaScript | CONFIRMED |
| D-03 | JWT via Spring Security OAuth2 Resource Server (Nimbus), HS256, 60 min, no refresh token, token in `sessionStorage` | First-party Spring libraries, fewer dependencies | jjwt; httpOnly cookie + CSRF | CONFIRMED |
| D-04 | Registration also collects `registeredLocation` | Required by FR-FD-04; spec lists only name/email/password for registration | Default location "Chennai" editable later (needs profile editing) | CONFIRMED |
| D-05 | New alerts start as `UNDER_INVESTIGATION` (no separate NEW state); UI labels unreviewed alerts `"Open (under investigation)"` (CD-009) | Spec defines exactly three statuses | Add `NEW` (needs approval) | CONFIRMED |
| D-06 | `fraud_cases` row created at first final decision, mirrored afterwards | Gives a persistent case record without extra statuses | Create case with every alert | CONFIRMED |
| D-07 | No release/unblock feature; false positive never changes transaction status | Spec makes release optional and requires explicit audited design | Implement audited release later | CONFIRMED |
| D-08 | Baselines and known locations use **approved** transactions only; repeat/frequency use all statuses | Prevents fraud from poisoning "normal"; attempts are the signal for rate rules | Use all statuses everywhere | CONFIRMED |
| D-09 | Per-customer `PESSIMISTIC_WRITE` lock on `customer_profiles` row during screening | Deterministic concurrent behaviour, simple | Advisory locks; optimistic retry | CONFIRMED |
| D-10 | Integration tests run against PostgreSQL DB `frauddb_test` on the Compose instance | Honors "no in-memory DB"; avoids Docker-in-Docker for Jenkins | Testcontainers | CONFIRMED |
| D-11 | Flyway SQL lives in `database/migrations/`, copied into the JAR by Maven resources | Matches mandated repo structure and keeps one source | Duplicate under `backend/src/main/resources` | CONFIRMED |
| D-12 | One PostgreSQL container hosts `frauddb`, `frauddb_test`, `sonarqube` (separate DBs/users); Artifactory OSS uses its default embedded DB (CD-011) | Fewer containers, less RAM | Separate Postgres per tool | CONFIRMED |
| D-13 | Artifactory repository `fraud-detection-maven-local`; publish `1.0.0-SNAPSHOT` from `main` | Single Maven repo is sufficient for the lab | Separate release/snapshot repos | CONFIRMED |
| D-14 | Jenkins triggered by SCM polling (`H/5 * * * *`) or manually; SonarQube Community Build analysis & Quality Gate run on `main` only (CD-008) | Local Jenkins cannot receive GitHub webhooks; Community Build supports single-branch analysis only | ngrok/webhook tunnel | CONFIRMED |
| D-15 | Auto-simulation runs are in-memory (lost on restart) and bounded | Avoids a new table; satisfies bounded-task requirement | Persist runs | CONFIRMED |
| D-16 | "Customer management" = list/search/detail (P0) + enable/disable (P1) | Smallest sensible interpretation | Read-only | CONFIRMED |
| D-17 | Weight sum may exceed 100 (cap applies) with a UI/API warning | Spec defines `min(100, Σ)` | Reject sums ≠ 100 | CONFIRMED |
| D-18 | Currency INR; analytics timezone `Asia/Kolkata`; timestamps UTC | Team is in India | Configurable per user | CONFIRMED |
| D-19 | Login throttling stored in `users` columns (P1) | Survives restarts, no extra library | In-memory/Bucket4j | CONFIRMED |
| D-20 | Single-rule scenarios may co-trigger other rules; result reports expected vs actual | Customer-specific rules make perfect isolation impossible for new customers | Hide co-triggered rules | CONFIRMED |
| D-21 | Frontend tests and a frontend CI stage are P2 | Spec priority | — | CONFIRMED |
| D-22 | Artifactory **OSS** (`releases-docker.jfrog.io/jfrog/artifactory-oss@sha256:7c5db680...`) verified at `T0-003`; no fallback needed | Reliability of the mandatory pipeline | Another pinned OSS version or JFrog-hosted free instance | CONFIRMED |
| D-23 | Admin provisioning only via startup bootstrap environment variables | "Secure initialization mechanism" | Controlled admin-creates-admin endpoint | CONFIRMED |
| D-24 | Customers requesting others' resources get 404, not 403 | No existence leak | 403 | CONFIRMED |
| D-25 | Customer-facing risk explanations use fixed plain-language summaries without thresholds | Avoids disclosing detection limits | Show full reasons | CONFIRMED |

---

## 15. Implementation handoff
Antigravity treats this document as the source of truth for structure and contracts. When something here is ambiguous or wrong, it must **not** improvise: record the question in the Change & Decision Log at the end of `todo.md`, continue with unaffected tasks, and let the team decide.
