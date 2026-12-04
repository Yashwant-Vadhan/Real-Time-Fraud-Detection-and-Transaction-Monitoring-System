# Chapters 1–2: Introduction, Methodology, Architecture, and Design

## 1. Problem Statement and Objectives

Financial and digital payment platforms face automated, repeated, high-value, and anomalous location/velocity transaction abuse. Evaluating transactions only in batch after settlement allows suspicious or high-risk activity to complete before intervention.

**Project Objectives:**
1. **Synchronous Real-Time Screening:** Evaluate every submitted transaction synchronously against configurable fraud rules before persistence completes, producing an explicit decision (`APPROVED`, `FLAGGED`, or `BLOCKED`).
2. **Explainable Risk Assessments:** Persist an immutable risk assessment with exact rule contributions, human-readable explanations, and a configuration snapshot for every transaction.
3. **End-to-End Investigation & Auditability:** Automatically generate alerts and customer notifications for flagged/blocked transactions, support administrator investigation state transitions (`UNDER_INVESTIGATION` -> `CONFIRMED_FRAUD` / `FALSE_POSITIVE`), mirror fraud cases, and record sanitized append-only audit logs.
4. **Role-Separated Web Interface & DevOps Discipline:** Deliver a React + TypeScript SPA with strict `CUSTOMER` and `ADMIN` views, backed by PostgreSQL, Flyway migrations, JUnit/Test-containers/PostgreSQL integration tests, JaCoCo coverage enforcement, and SonarQube Quality Gate checks.

---

## 2. Methodology

The system was developed iteratively across phased milestones (`Phase 0` through `Phase 8`) tracked in [todo.md](../planning/todo.md) against [PRD.md](../planning/PRD.md), [DESIGN.md](../planning/DESIGN.md), and [TECH_RULES.md](../planning/TECH_RULES.md):
- **Contract-First Modular Monolith:** Clear package boundaries under `com.frauddetection` (`auth`, `customer`, `transaction`, `fraud`, `risk`, `alert`, `investigation`, `notification`, `simulation`, `analytics`, `audit`, `common`), with `fraud` decoupled from `transaction` via `TransactionHistoryPort`.
- **PostgreSQL-Backed Integration Testing:** All `*IT` tests execute single-threaded against real PostgreSQL (`frauddb_test`) with Flyway migrations rather than in-memory databases, ensuring locking, constraints, and timezone queries behave identically to production/dev.
- **Continuous Quality Enforcement:** Surefire (`140` unit tests), Failsafe (`142` integration tests), JaCoCo (`>= 70%` overall, `>= 90%` `fraud`/`risk`), Vitest (`9` frontend tests), Newman (`43` requests), JMeter (`10/25/50` users), and SonarQube (`Fraud Detection Gate`).

---

## 3. System Architecture and Module Design

```mermaid
flowchart LR
    UI["React 19 + Vite SPA\n(/customer/*, /admin/*)"] -->|"/api/v1 (JWT Bearer)"| API["Spring Boot 4 / Java 21\nREST Controllers & SecurityConfig"]
    API --> TX["TransactionProcessingService\n(Advisory Lock + Atomic Pipeline)"]
    TX --> FR["FraudRuleEngine\n(5 Configurable Rules)"]
    TX --> RK["RiskScoringEngine &\nRiskScreeningService"]
    TX --> AL["AlertService &\nNotificationService"]
    API --> INV["InvestigationService &\nFraudCaseService"]
    API --> SIM["AutoSimulationService &\nFraudScenarioService"]
    API --> AN["AnalyticsQueryRepository"]
    TX --> PG[("PostgreSQL 17\n(Flyway V1..V5)")]
    INV --> PG
    AN --> PG
    API --> AU["AuditService\n(Append-Only Sanitized Trail)"] --> PG
```

### Backend Modules (`backend/src/main/java/com/frauddetection/`)
- **`auth`**: Registration, BCrypt login, JWT issuance/validation, 5-failure account throttling (`429`), and admin bootstrap (`AdminBootstrapService`).
- **`customer`**: Customer profile provisioning, read-only profile queries, and administrator customer inspection.
- **`transaction`**: Transaction ingestion (`POST /api/v1/customer/transactions`), normalization, `TransactionProcessingService`, and `JpaTransactionHistoryAdapter`.
- **`fraud`**: Five `FraudRule` implementations (`HIGH_VALUE`, `REPEATED_TXN`, `UNUSUAL_SPENDING`, `UNUSUAL_LOCATION`, `HIGH_FREQUENCY`), `FraudRuleEngine`, `RuleConfigService`, and `RuleConfigValidator`.
- **`risk`**: `RiskScoringEngine`, `RiskClassifier`, `RiskScreeningService`, and immutable `RiskAssessment` persistence.
- **`alert` & `investigation`**: `FraudAlert`, `AlertStatusHistory`, `InvestigationNote`, `FraudCase`, and state-machine enforcement (`InvestigationService`).
- **`notification`**: Customer-safe alert notifications and read/read-all state.
- **`simulation`**: Bounded `AutoSimulationService` (max 20 concurrent runs, per-customer 1,000-tx cap) and 8 deterministic `FraudScenarioService` scenarios.
- **`analytics` & `audit`**: `Asia/Kolkata` bucketed analytics (`AnalyticsQueryRepository`) and sanitized `AuditService` (`REQUIRES_NEW` for `LOGIN_FAILURE`).

---

## 4. Database Design (`database/migrations/V1__...V5__`)

PostgreSQL 17 schema managed by Flyway:
- **`V1`**: `users`, `customer_profiles`, `transactions` (with composite history indexes on `(customer_id, status, transaction_timestamp)` and `(customer_id, transaction_timestamp)`).
- **`V2`**: `fraud_rule_configurations`, `risk_classification_config`, `risk_assessments` (storing `triggered_rules` and `config_snapshot` JSONB), `audit_logs` (append-only).
- **`V3`**: Seeds default `PRD Appendix A` rule weights/parameters (`30/25/20/15/10`) and classification thresholds (`30/60`).
- **`V4`**: `fraud_alerts`, `alert_status_history`, `investigation_notes`, `fraud_cases`, `notifications`.
- **`V5`**: Composite and status indexes for alert, case, notification, and audit query paths.

---

## 5. Security Design

- **Stateless JWT Authentication:** HS256 JWTs (`JwtEncoder`/`JwtDecoder`) carry `sub` (user ID), `role` (`CUSTOMER` / `ADMIN`), `iat`, `exp`, and `iss`; Spring Security runs with `SessionCreationPolicy.STATELESS`.
- **RBAC & Ownership Isolation:** Public routes (`/api/v1/auth/register`, `/api/v1/auth/login`, `/api/v1/reference/locations`, `/actuator/health`); `/api/v1/customer/**` requires `ROLE_CUSTOMER`; `/api/v1/admin/**` requires `ROLE_ADMIN`. Customer reads of foreign resources return `404`.
- **Credential & Input Hardening:** BCrypt hashing, `PasswordPolicyValidator`, 5-attempt login lockout (`15` min), RFC 7807 `ProblemDetail` error responses without stack traces, and `AuditDetailsSanitizer` stripping sensitive keys (`password`, `hash`, `token`, `secret`).

---

## 6. Transaction Processing Pipeline

```mermaid
flowchart TD
    A["POST /api/v1/customer/transactions"] --> B["Acquire PostgreSQL per-customer advisory lock\n(10s timeout -> 503 PROCESSING_BUSY)"]
    B --> C["Normalize merchant & location;\nassign server UTC timestamp"]
    C --> D["FraudRuleEngine evaluates enabled rules\nagainst TransactionHistoryPort"]
    D --> E["RiskScoringEngine sums weights (cap 100)\n& classifies NORMAL / SUSPICIOUS / HIGH_RISK"]
    E --> F["Persist Transaction + immutable RiskAssessment"]
    F --> G{"SUSPICIOUS or HIGH_RISK?"}
    G -- No --> H["Commit TX -> 201 APPROVED"]
    G -- Yes --> I["Create FraudAlert + initial History +\nNotification + Audit (ALERT_CREATED)"]
    I --> J["Commit TX -> 201 FLAGGED / BLOCKED"]
```

All persistence steps (transaction, risk assessment, alert, status history, notification, and audit entry) execute inside a single ACID database transaction; any exception rolls back the entire unit of work cleanly.
