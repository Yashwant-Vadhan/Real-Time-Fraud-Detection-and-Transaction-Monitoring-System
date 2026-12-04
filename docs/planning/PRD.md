# PRD — Real-Time Fraud Detection and Transaction Monitoring System

| | |
|---|---|
| **Document** | Product Requirements Document (PRD) |
| **Version** | 1.0 (planning baseline) |
| **Date** | 2026-12-04 |
| **Team** | Yashwant Vadhan (YV), Sushil Kumar (SK), Yaashwanth (YW), Vishal Khanna (VK) |
| **Implementer** | Antigravity (AI coding agent) working from these documents |
| **Companion documents** | [TECH_RULES.md](TECH_RULES.md) · [DESIGN.md](DESIGN.md) · [todo.md](todo.md) · [../../README.md](../../README.md) |
| **Status** | Planning complete. No application code exists yet. |

---

## 0. How to read this document

**Priority legend** (used in every requirement and task):

| Tag | Meaning | Rule |
|---|---|---|
| **P0** | Mandatory | Release-blocking. Must be done and verified. |
| **P1** | Important | Done after the P0 application is stable. |
| **P2** | Optional | Must never delay P0/P1 work. |

**Source-of-truth order** (if two documents disagree, the higher one wins, then fix the lower one):
1. The original project specification supplied by the team (transcribed into these documents).
2. `PRD.md` (what to build) → 3. `DESIGN.md` (how it is structured) → 4. `TECH_RULES.md` (how it is built and verified) → 5. `todo.md` (order of work) → 6. `README.md` (public summary).

**Requirement IDs** (`FR-*`, `NFR-*`, `DR-*`, `DOC-*`, `OPT-*`) in §4 are the traceability keys. Every task in `todo.md` lists the IDs it satisfies in its `Requires` field, and `python docs/planning/next_task.py validate` fails if an ID here has no task.

**Decision Log:** places where the original specification left room for interpretation are recorded as `D-xx` in [DESIGN.md §14](DESIGN.md). Each is a *proposed default* the team confirms in task `T0-002`. Nothing in this PRD adds a feature beyond the approved scope; where a minimal interpretation was needed it is flagged.

---

## 1. Executive Summary

| Item | Description |
|---|---|
| **Project name** | Real-Time Fraud Detection and Transaction Monitoring System |
| **Problem** | Digital payments (UPI/card) can be abused. Static global limits ignore individual customer behaviour, and fraud teams need explainable, configurable screening plus a structured investigation process. |
| **Solution** | A full-stack web application that screens each simulated transaction in real time against five configurable rules, produces an explainable weighted risk score (0–100), classifies and auto-blocks high-risk transactions (simulated), raises alerts, and gives administrators an investigation workflow. Customers get their own dashboard, transaction simulator and in-app notifications. |
| **Audience** | (1) Faculty evaluating a DevOps Laboratory project; (2) the four-member student team; (3) future readers of the public GitHub repository. |
| **Positioning** | A configurable, customer-aware fraud detection **prototype** with explainable risk scoring, automated monitoring, administrator-driven investigation, and an automated DevOps pipeline (Jenkins + SonarQube + Artifactory). |
| **Honesty constraints** | The system processes **simulated transactions only**; it never connects to a payment gateway. The risk score is a rule-based indicator, **not a probability of fraud**. Weights and thresholds are initial design values, **not empirically calibrated**. The project must **not** claim production banking-grade security or validated fraud-prediction accuracy, and must not claim throughput figures not backed by benchmark results. |

---

## 2. Goals, scope and non-goals

### 2.1 Goals
**Primary:** build a functional fraud-monitoring platform *and* demonstrate an end-to-end DevOps workflow using the mandatory technologies.

| Goal | Measure |
|---|---|
| Working application | All "Application" acceptance items in §9 pass |
| Explainable detection | Every assessed transaction stores score, triggered rules, per-rule reasons, and the configuration snapshot used |
| Mandatory DevOps pipeline | Jenkins runs 10 stages green; Quality Gate failure and test failure each demonstrably block publishing; JAR retrievable from Artifactory |
| Evidence | Build logs, test reports, Sonar dashboard, Artifactory listing, screenshots stored in the repo |

### 2.2 In scope
Modular-monolith Java/Spring Boot backend; React frontend; PostgreSQL with Flyway; JWT/RBAC (Customer, Administrator); transaction simulation (manual, automatic, fraud-scenario); five-rule detection engine; weighted scoring; alerts, investigation, fraud cases, audit log, in-app notifications; Docker Compose infrastructure; Jenkins/SonarQube/Artifactory pipeline; Postman and JMeter testing; documentation. Optional: public deployment, frontend tests.

### 2.3 Explicit non-goals (do not build)
Real payment gateways or real card/UPI data · microservices, Kafka, RabbitMQ or other distributed infrastructure · ML/trained models · email/SMS/push notifications (future enhancement only) · **release/unblock of blocked transactions** (spec makes it optional; not implemented, see D-07) · refresh tokens, MFA, social login, password reset · admin-creates-admin UI · profile editing · dark mode · internationalisation · real GPS location.

---

## 3. Personas and user stories

### 3.1 Personas
| Persona | Description | Pain points | Goals |
|---|---|---|---|
| **Customer** (e.g., a student using UPI/cards) | Registers publicly, uses the customer dashboard | Cannot tell why a payment was flagged; fear of account misuse | See own transactions, alerts and plain-language reasons; try the simulator |
| **Administrator** (fraud analyst) | Provisioned out-of-band; uses admin dashboard | Fixed global limits cause false positives/negatives; no audit trail | Monitor all activity, tune rules, investigate alerts, keep a defensible record |

### 3.2 User stories (grouped by module)
**Authentication** — As a customer I want to register and log in securely so that my data is private. As an administrator I want my account to be provisioned separately so that nobody can self-register as an admin.
**Transactions** — As a customer I want to create manual simulated transactions and view my history. As an administrator I want to search and filter all transactions.
**Simulation** — As a customer I want automatic generation at a configurable rate/count and fraud scenarios so that I can see the detector work, without unbounded background load.
**Detection** — As an administrator I want to enable/disable rules and tune weights/thresholds so that detection matches risk appetite; as a customer I want unfamiliar behaviour judged against *my* history.
**Alerts/Investigation** — As an administrator I want to open an alert, see the score breakdown and customer history, add notes, set a status with final findings, and review history so that decisions are traceable.
**Notifications** — As a customer I want in-app notifications for alerts on my transactions.
**Audit** — As an administrator I want an audit log of privileged actions.

---

## 4. Requirement catalogue

Each row: ID · requirement · priority. Verification is defined by the tasks in `todo.md` and the acceptance list in §9.

### 4.1 Authentication, users and customers
| ID | Requirement | Pri |
|---|---|---|
| FR-AUTH-01 | Customers register with name, email, password and registered location (D-04). Role is always `CUSTOMER`; any client-supplied role is ignored. | P0 |
| FR-AUTH-02 | Login returns a stateless JWT; `GET /auth/me` returns the current user. Login errors never reveal whether the email exists. | P0 |
| FR-AUTH-03 | Passwords hashed with BCrypt; password policy enforced (min 8 chars, ≥1 letter, ≥1 digit, ≤72 bytes). | P0 |
| FR-AUTH-04 | Administrator accounts are created only by a secure bootstrap (environment-supplied credentials at startup when no admin exists). Public registration can never create an admin. | P0 |
| FR-AUTH-05 | Role-based access enforced **server-side** on every endpoint; customers can access only their own data (others' records return 404); admin routes reject customers (403). | P0 |
| FR-AUTH-06 | Disabled accounts cannot authenticate or use an existing token. | P1 |
| FR-AUTH-07 | Login throttling: 5 consecutive failures lock the account for 15 minutes (HTTP 429). | P1 |
| FR-CUS-01 | Customer can view their own profile (read-only). | P0 |
| FR-CUS-02 | Admin can list/search customers and view a customer's detail, statistics and transaction history. | P0 |
| FR-CUS-03 | Admin can enable/disable a customer account (audited). Interpretation of "customer management" (D-16). | P1 |

### 4.2 Transactions and simulation
| ID | Requirement | Pri |
|---|---|---|
| FR-TXN-01 | Persist transactions with: id, customerId, amount, merchantName, transactionType (UPI/CARD), location, server-assigned timestamp, status, riskScore, riskClassification, plus source. Strict validation; no card/credential data. | P0 |
| FR-TXN-02 | Customers generate manual simulated transactions; each is screened synchronously and the result returned. | P0 |
| FR-TXN-03 | Customers list (filter/paginate) and view details of their own transactions, including risk classification and explanation. | P0 |
| FR-TXN-04 | Admins search/filter all transactions (text, status, classification, type, customer, date range) and view detail with risk-score breakdown. | P0 |
| FR-SIM-01 | Automatic generation with configurable frequency (interval) and transaction count; start/stop/status; one run per customer. | P0 |
| FR-SIM-02 | Fraud-scenario generator producing transactions designed to trigger each individual rule and combinations (8 scenarios, DESIGN §7.5). | P0 |
| FR-SIM-03 | Synthetic data only; strict bounds on run size, concurrency, and per-customer simulated-transaction cap so there are no unbounded tasks or database growth. | P0 |

### 4.3 Fraud detection, scoring, status
| ID | Requirement | Pri |
|---|---|---|
| FR-FD-01 | **High value:** flag amounts above an admin-configured absolute limit **or** far above the customer's own historical maximum. | P0 |
| FR-FD-02 | **Repeated:** flag repeated/similar transactions (same customer, merchant, amount within tolerance) within a configurable window and count. | P0 |
| FR-FD-03 | **Unusual spending:** compare with the customer's historical median × configurable multiplier; sensible fallback threshold when history is insufficient. | P0 |
| FR-FD-04 | **Unusual location:** flag locations not in the customer's registered location or previous approved-transaction locations. Contributes risk only; never alone proves fraud. | P0 |
| FR-FD-05 | **Abnormal frequency:** flag when transactions in a configurable window exceed a configurable maximum. | P0 |
| FR-FD-06 | All five rules are independently enable/disable-able, configurable and testable; rules are pluggable (new rule needs no change to the engine or pipeline). | P0 |
| FR-RSK-01 | Weighted scoring `R = min(100, Σ wᵢ·Iᵢ)`; score range 0–100 always preserved. | P0 |
| FR-RSK-02 | Classification Normal / Suspicious / High-risk using admin-configurable thresholds (defaults 0–29 / 30–59 / 60–100). | P0 |
| FR-RSK-03 | Store risk score, raw (uncapped) score, triggered rules with reasons, explanation text and configuration snapshot for every assessed transaction; assessments are immutable. | P0 |
| FR-RSK-04 | Validate admin-configured weights, parameters and thresholds; invalid configuration is rejected, never silently applied. | P0 |
| FR-RSK-05 | UI and docs never describe the score as a fraud probability or claim validated accuracy. | P0 |
| FR-STS-01 | Transaction status (Approved/Flagged/Blocked) is stored separately from risk classification (Normal/Suspicious/High-risk). | P0 |
| FR-STS-02 | High-risk transactions are automatically **Blocked**; suspicious ones are **Flagged**; normal ones **Approved**. | P0 |

### 4.4 Alerts, investigation, cases, notifications
| ID | Requirement | Pri |
|---|---|---|
| FR-ALR-01 | Generate an alert for every Suspicious and High-risk transaction (High-risk = urgent severity). One alert per transaction. | P0 |
| FR-ALR-02 | Admin lists alerts (filters) and opens an alert with transaction, score breakdown, triggered rules, customer details, notes and history. | P0 |
| FR-INV-01 | Investigation statuses: Under Investigation, Confirmed Fraud, False Positive, with the transition rules in DESIGN §8. | P0 |
| FR-INV-02 | Admins add investigation notes (immutable, attributed, timestamped). | P0 |
| FR-INV-03 | Every status change records admin identity, timestamp and comment in an investigation history. | P0 |
| FR-INV-04 | Investigation never overwrites the original risk assessment; a False Positive outcome does **not** unblock a blocked transaction (no release feature, D-07). | P0 |
| FR-INV-05 | Final findings are mandatory when setting Confirmed Fraud or False Positive. | P0 |
| FR-CAS-01 | Persist a fraud case record for investigated alerts (created at first final decision; mirrors status thereafter, D-06). | P0 |
| FR-CAS-02 | Admin lists/filters fraud cases and opens case detail with investigation history. | P0 |
| FR-NTF-01 | In-app notifications for customers when an alert is raised on their transaction; list, mark read, mark all read. | P0 |

### 4.5 Configuration, audit, analytics, database
| ID | Requirement | Pri |
|---|---|---|
| FR-CFG-01 | Admin configures per-rule: enabled, weight, rule parameters (limits, windows, multipliers, counts). Optimistic-locking prevents lost updates. | P0 |
| FR-CFG-02 | Admin configures classification thresholds (`suspiciousMin`, `highRiskMin`). | P0 |
| FR-AUD-01 | Append-only audit log of security-relevant and administrative actions (DESIGN §9), never containing secrets. | P0 |
| FR-AUD-02 | Admin views/filters audit logs. | P0 |
| FR-ANA-01 | Admin analytics: totals by classification/status, risk distribution, daily activity trend. | P0 |
| FR-ANA-02 | Customer overview statistics for their own data. | P0 |
| FR-DB-01 | PostgreSQL schema managed only through Flyway migrations (never `ddl-auto` changes); PostgreSQL in dev, test and prod (no in-memory DB). | P0 |
| FR-DB-02 | Primary/foreign keys, unique constraints, CHECK constraints, indexes for history queries, timestamps; no payment credentials stored. | P0 |

### 4.6 User interface
| ID | Requirement | Pri |
|---|---|---|
| FR-UI-01 | Login/registration screens, role-based routing, separate customer and admin layouts, consistent error/empty/loading states. | P0 |
| FR-ADM-01 | Admin **Overview**: total/normal/suspicious/high-risk/blocked counts, recent alerts, risk distribution chart, activity trend chart. | P0 |
| FR-ADM-02 | Admin **Transactions**: listing, search, filters, date range, detail, risk-score explanation. | P0 |
| FR-ADM-03 | Admin **Fraud Alerts**: listing, severity, detail, investigation status and actions. | P0 |
| FR-ADM-04 | Admin **Customers**: listing/search and detail. | P0 |
| FR-ADM-05 | Admin **Detection Rules**: enable/disable, weights, thresholds, windows, deviation, frequency limits, classification thresholds. | P0 |
| FR-ADM-06 | Admin **Fraud Cases**: confirmed-fraud and false-positive records, history, case detail. | P0 |
| FR-ADM-07 | Admin **Audit Logs**. | P0 |
| FR-CDB-01 | Customer **Personal Overview** with personal statistics. | P0 |
| FR-CDB-02 | Customer **My Transactions** with filters and risk explanations. | P0 |
| FR-CDB-03 | Customer **My Alerts** (and notification bell). | P0 |
| FR-CDB-04 | Customer **Transaction Simulator** (manual, automatic, fraud scenarios). | P0 |
| FR-CDB-05 | Customer **My Profile** (read-only). | P0 |

### 4.7 Non-functional requirements
| ID | Requirement | Pri |
|---|---|---|
| NFR-SEC-01 | No passwords, keys, tokens or DB credentials in version control; secrets via environment/Jenkins Credentials. | P0 |
| NFR-SEC-02 | Server-side input validation on all inputs; uniform RFC 7807-style error responses with no stack traces. | P0 |
| NFR-SEC-03 | Exact-origin CORS, stateless auth, standard security headers, HTTPS for any public deployment. | P0 |
| NFR-SEC-04 | No real payment data anywhere (synthetic only). | P0 |
| NFR-PERF-01 | JMeter measures response time, throughput, errors and concurrency; a target is set from **measured** results; no unsupported throughput claims. | P1 |
| NFR-PERF-02 | History queries are indexed and bounded; list endpoints paginated (max page size 100). | P0 |
| NFR-REL-01 | Transaction screening + persistence is atomic and safe under concurrent requests from the same customer (per-customer serialization, DESIGN §3.2). | P0 |
| NFR-REL-02 | Background work is bounded (pool size, run size, interval, caps) and shut down cleanly. | P0 |
| NFR-MNT-01 | Modular monolith with layered architecture and the dependency rules in DESIGN §2.4. | P0 |
| NFR-MNT-02 | Planning documents stay consistent; `todo.md` reflects real progress. | P0 |
| NFR-USA-01 | Responsive (mobile → desktop), WCAG 2.1 AA-oriented UI (contrast, keyboard, labels, non-colour-only status). | P0 |
| NFR-TST-01 | P0 test suite: JUnit 5 unit tests, Mockito service tests, Spring Boot integration tests, rule/scoring/status/auth/investigation tests. | P0 |
| NFR-TST-02 | Coverage targets (TECH_RULES §10.4): fraud+risk packages ≥ 90% line, overall ≥ 70% line. | P0 |
| NFR-TST-03 | P1 tests: Postman collection, JMeter, concurrent simulation, DB performance checks, E2E workflow validation. | P1 |
| NFR-TST-04 | P2 tests: Vitest + React Testing Library component tests. | P2 |

### 4.8 DevOps, documentation, optional
| ID | Requirement | Pri |
|---|---|---|
| DR-GIT-01 | Git + GitHub with meaningful commits, feature branches, complete source pushed, no secrets. | P0 |
| DR-MVN-01 | Maven with Maven Wrapper; executable Spring Boot JAR; Maven used for build, test, package, publish. | P0 |
| DR-TST-01 | Build fails on compilation errors or mandatory test failures; test and coverage reports generated. | P0 |
| DR-SNR-01 | SonarQube analysis via SonarScanner for Maven (bugs, smells, vulnerabilities, maintainability, coverage, duplication). | P0 |
| DR-SNR-02 | A Quality Gate is configured and enforced; thresholds are never lowered merely to pass. | P0 |
| DR-ART-01 | Artifactory (OSS, local Docker) with a Maven repository; validated JAR published and retrievable. | P0 |
| DR-JEN-01 | Jenkins (Docker) declarative `Jenkinsfile` with the 10 required stages. | P0 |
| DR-JEN-02 | Pipeline fails on compile/test/Quality-Gate failure, publishes only validated artifacts, credentials only in Jenkins Credentials. | P0 |
| DR-INF-01 | Docker Compose for Jenkins, SonarQube, Artifactory, PostgreSQL with persistent volumes, health checks, env-based config. | P0 |
| DR-INF-02 | Minimum resource requirements and a practical staged startup procedure are documented from measurements. | P0 |
| DOC-01 | PRD, TECH_RULES, DESIGN, todo kept current when decisions change. | P0 |
| DOC-02 | README with overview, features, architecture, setup, DevOps workflow, screenshots, test results, deployment URL if any. | P0 |
| DOC-03 | Project report prepared (methodology, architecture, testing, DevOps, limitations, future work). | P0 |
| DOC-04 | Evidence: screenshots, test reports, Sonar/Jenkins/Artifactory proof stored in the repository. | P0 |
| OPT-DEP-01 | Optional public deployment (Vercel + Render + Neon) within free tiers; never blocks submission. | P2 |
| OPT-TST-01 | Optional Vitest / React Testing Library tests. | P2 |
| OPT-EML-01 | Email/external notification integration — **future enhancement, documented only**, not built. | P2 |

---

## 5. Functional specifications

### 5.1 Authentication and users
* **Registration** (`FR-AUTH-01/03`): inputs `name` (2–100), `email` (valid, ≤254, stored lower-case, unique case-insensitively), `password` (policy above), `registeredLocation` (must be one of the allowed locations, Appendix B). Output: created user summary. Edge cases: duplicate email → 409; extra/unknown fields (e.g., `role`) ignored.
* **Login** (`FR-AUTH-02`): output `accessToken`, `expiresIn`, user summary. Wrong email or password → identical 401. JWT validity 60 minutes; no refresh token (D-03).
* **Admin bootstrap** (`FR-AUTH-04`): at startup, if no `ADMIN` user exists and `APP_BOOTSTRAP_ADMIN_EMAIL` + `APP_BOOTSTRAP_ADMIN_PASSWORD` are present and valid, create the admin; otherwise log a warning (never the password). Passwords are never logged or committed.
* **Authorization** (`FR-AUTH-05`): `/api/v1/admin/**` → `ADMIN` only; `/api/v1/customer/**` → `CUSTOMER` only; `/api/v1/auth/register`, `/auth/login`, `/reference/locations`, `/actuator/health` public; everything else authenticated. A customer requesting another customer's resource receives **404** (no existence leak).

### 5.2 Transactions (`FR-TXN-*`)
* **Create (manual):** `amount` (0.01–10,000,000.00, ≤ 2 decimals, INR), `merchantName` (1–120 chars, not blank, no control characters), `transactionType` (`UPI`|`CARD`), `location` (allowed list). Server sets `customerId` (from token), timestamp (UTC server clock — clients cannot set or back-date it), and screening results. Response contains the full result (status, score, classification, explanation).
* **Customer list/detail:** filters `status`, `riskClassification`, `transactionType`, `from`, `to`; pagination; default sort newest first.
* **Admin list/detail:** additionally `q` (merchant, customer name/email, or exact transaction id) and `customerId`.
* **Status vs classification:** independent fields (FR-STS-01). Investigation outcomes never alter either.

### 5.3 Simulation (`FR-SIM-*`)
* **Automatic:** parameters `count` (1–50, default 10) and `intervalSeconds` (1–60, default 5). One active run per customer; at most 20 active runs system-wide; runs stop on completion, manual stop, account disable, cap reached or application shutdown. Run state is in-memory and lost on restart (D-15). Generated data is synthetic (merchant list, amount and location distributions in DESIGN §7.3).
* **Fraud scenarios:** 8 scenarios (DESIGN §7.5) run synchronously through the **same** screening pipeline (no bypass). Each response reports expected rules versus rules actually triggered. A scenario aimed at one rule may co-trigger others (D-20). Max 12 transactions per scenario run.
* **Bounds:** each customer may own at most 1,000 simulated (non-manual) transactions; beyond that, simulation returns 409 `SIMULATION_CAP_REACHED`. Manual transactions are not capped. Cleanup of old data is a manual development-database operation, not a feature.

### 5.4 Alerts, investigation, cases, notifications
* Alert created inside the same database transaction as the screened transaction when classification is Suspicious (severity `STANDARD`) or High-risk (severity `URGENT`).
* Initial investigation status is `UNDER_INVESTIGATION` (D-05). Allowed transitions: `UNDER_INVESTIGATION → CONFIRMED_FRAUD | FALSE_POSITIVE`; `CONFIRMED_FRAUD | FALSE_POSITIVE → UNDER_INVESTIGATION` (reopen, reason required). Direct final-to-final moves and no-op moves are rejected (409 `INVALID_STATUS_TRANSITION`).
* Final status requires `findings` (10–2,000 chars); reopening requires `reason` (5–500 chars). Notes are 1–2,000 chars.
* On the first final decision a fraud case is created; afterwards its status, findings and decision metadata mirror the alert (DESIGN §8). History rows are never edited or deleted.
* Customer notification created per alert: title/message in DESIGN §8.4. Customers see alert status but never investigation notes, findings, or configuration details (DESIGN §4.4).

### 5.5 Detection rule configuration (`FR-CFG-*`, `FR-RSK-04`)
Admin edits one rule at a time (enabled, weight, params) with an optimistic `version`; thresholds are edited separately. Changes apply to the **next** transaction processed. Validation rules are listed in DESIGN §6.8. Every change is audited with before/after values.

### 5.6 Dashboards
Admin pages (FR-ADM-01…07) and customer pages (FR-CDB-01…05) are specified screen-by-screen in DESIGN §11. Analytics definitions (what "Blocked", "trend" etc. mean) are in DESIGN §12.

---

## 6. Fraud detection and risk scoring behaviour

All comparisons use `BigDecimal`; timestamps are the server-assigned transaction time. "History" excludes the transaction being assessed unless stated.

| Rule | Triggers when | Counts which prior transactions |
|---|---|---|
| **HIGH_VALUE** | `amount >` `absoluteLimit`, **or** (customer has ≥ `minHistoryCount` approved transactions in `historyWindowDays` **and** `amount >` `customerMaxFactor` × customer's largest approved amount in that window) | Approved only (baseline) |
| **REPEATED_TXN** | Number of matching transactions in the last `windowSeconds` **including the current one** ≥ `repeatCount`. Matching = same customer, same normalized merchant, amount within `amountTolerancePercent` of the current amount | All statuses |
| **UNUSUAL_SPENDING** | If approved history in `baselineWindowDays` (latest `baselineMaxSamples`) has ≥ `minHistoryCount` entries: `amount >` median × `deviationMultiplier`. Otherwise (insufficient history): `amount >` `fallbackThreshold` | Approved only (baseline) |
| **UNUSUAL_LOCATION** | Normalized location not in {registered location} ∪ {locations of approved transactions in `lookbackDays`} | Approved only |
| **HIGH_FREQUENCY** | Transactions by the customer in the last `windowSeconds` **including the current one** `>` `maxTransactions` | All statuses |

**Boundary rules (tested explicitly):** amount comparisons are strict (`>`); an amount exactly equal to a limit does not trigger. Window membership is inclusive: a prior transaction exactly `windowSeconds` old **is** counted; one millisecond older is not. Matching text is compared after trim + lower-case + whitespace collapse.

**Why approved-only baselines (D-08):** blocked or flagged activity must not shift a customer's "normal"; but repeated/frequency counting uses all statuses because attempts are themselves the signal.

**Scoring:** `rawScore = Σ weight` of triggered **enabled** rules; `riskScore = min(100, rawScore)`. **Classification:** `riskScore < suspiciousMin → NORMAL`; `suspiciousMin ≤ riskScore < highRiskMin → SUSPICIOUS`; `riskScore ≥ highRiskMin → HIGH_RISK`. **Status:** NORMAL→APPROVED, SUSPICIOUS→FLAGGED, HIGH_RISK→BLOCKED.

**Consequences of the initial values (worked examples — scoring-unit arithmetic per CD-007; end-to-end `HIGH_VALUE` alone requires a high-spend history, whereas a new customer also triggers `UNUSUAL_SPENDING` → 50):**
* Location alone = 15 → Normal/Approved (location alone never proves fraud, FR-FD-04).
* High value alone = 30 → Suspicious/Flagged. High value + unusual location = 45 → Suspicious.
* High value + repeated + unusual spending = 75 → High-risk/Blocked. All five = 100 (raw 100, no capping needed at defaults).
* Repeated alone (25) or unusual spending alone (20) → Normal. Repeated + frequency = 35 → Suspicious.

### Appendix A — Canonical default configuration (seeded by migration V3)
| Rule code | Enabled | Weight | Parameters (defaults) |
|---|---|---:|---|
| `HIGH_VALUE` | true | 30 | `absoluteLimit` 50000.00 · `customerMaxFactor` 1.5 · `minHistoryCount` 5 · `historyWindowDays` 90 |
| `REPEATED_TXN` | true | 25 | `repeatCount` 3 · `windowSeconds` 300 · `amountTolerancePercent` 0.0 |
| `UNUSUAL_SPENDING` | true | 20 | `deviationMultiplier` 3.0 · `minHistoryCount` 5 · `baselineWindowDays` 90 · `baselineMaxSamples` 100 · `fallbackThreshold` 20000.00 |
| `UNUSUAL_LOCATION` | true | 15 | `lookbackDays` 180 |
| `HIGH_FREQUENCY` | true | 10 | `maxTransactions` 5 · `windowSeconds` 600 |
| **Classification thresholds** | | | `suspiciousMin` 30 · `highRiskMin` 60 |

These are starting design values, **not** experimentally established fraud probabilities. A real system would calibrate them using labelled history, false-positive analysis and ongoing monitoring.

### Appendix B — Allowed (synthetic) locations
Chennai, Mumbai, Delhi, Bengaluru, Hyderabad, Kolkata, Pune, Ahmedabad, Jaipur, Kochi, Coimbatore, Lucknow, Dubai, Singapore, London, New York. Served by `GET /api/v1/reference/locations`; configured in `app.locations.allowed`.

---

## 7. Non-functional requirements (measurable where possible)

| Area | Target | IDs |
|---|---|---|
| Security | BCrypt (cost 12 in prod, 4 in tests); JWT HS256 with ≥ 32-byte secret from environment; all authorization server-side; secrets never committed | NFR-SEC-01…04 |
| Performance | Measured with Apache JMeter `5.6.3` (`tests/jmeter/fraud-detection-load-plan.jmx`, BCrypt-12, Hikari pool 10, PostgreSQL `17.12`, JDK 21) on two local Windows 11 hosts — Host A (AMD Ryzen 7 7840HS 8C/16T, 15.3 GB RAM; `docs/evidence/jmeter-baseline-results.md`) and Host B (Intel Core i7-10750H 6C/12T, 15.78 GiB RAM; `docs/evidence/jmeter-load-results.md`): **0.00% error rate** across 10/25/50 virtual users; at 25 users (+5 same-customer): overall `p95` `285–333 ms` (`21.17–35.35 req/s`), `POST /api/v1/customer/transactions` `p95` `32–35 ms` (unique) and `43–57 ms` (same-customer lock); at 50 users (+5–10 same-customer): overall `p95` `289–408 ms` (`29.02–63.45 req/s`), `POST /api/v1/customer/transactions` `p95` `32–35 ms` (unique) and `49–99 ms` (same-customer lock). **Measured target (`CD-010` / `CD-017`):** `p95 ≤ 450 ms` overall (including BCrypt-12 auth) and `p95 ≤ 100 ms` for `POST /api/v1/customer/transactions` at 25–50 virtual users with `< 1%` error rate on the documented single-host specifications (no claims beyond 50 users). | NFR-PERF-01 |
| Query efficiency | Customer history queries use composite index `(customer_id, transaction_timestamp DESC)`; page size ≤ 100 | NFR-PERF-02 |
| Reliability | Concurrent same-customer requests produce deterministic counts (verified by integration test); no unbounded threads/tables | NFR-REL-01/02 |
| Maintainability | Layered modules, no cross-module repository access (except analytics read model), coverage targets, Sonar Quality Gate | NFR-MNT-01, NFR-TST-02 |
| Usability/Accessibility | Breakpoints 360 / 768 / 1024 / 1280 px; WCAG 2.1 AA contrast (≥ 4.5:1 text); keyboard operable; badges carry text + icon, not colour only | NFR-USA-01 |
| Portability | Whole stack reproducible from documented steps; Maven Wrapper; Docker Compose | DR-MVN-01, DR-INF-01 |
| Resource use | Local infra footprint measured and documented (T0-010); staged startup via Compose profiles | DR-INF-02 |

---

## 8. Assumptions and constraints
* Faculty-mandated stack and tools (Java/Spring Boot/Maven/PostgreSQL/React/JUnit 5/Mockito/SonarQube/Artifactory/Jenkins/Docker) are fixed; versions are recorded in TECH_RULES §2 after verification at `T0-003`.
* Jenkins, SonarQube and Artifactory run locally; they are never exposed publicly.
* Jenkins cannot receive GitHub webhooks from the internet on a laptop; builds are triggered by SCM polling or manually (D-14).
* Single-currency (INR) system; timestamps stored in UTC; analytics day boundaries use `Asia/Kolkata` (D-18).
* Team availability varies; the helper script supports availability flags and task take-over (see todo.md).

---

## 9. Final acceptance criteria (mirrors the original specification §21)

### Application
- [ ] Customer registration and authentication work (FR-AUTH-01/02/03)
- [ ] Administrator authentication works via bootstrap-provisioned account (FR-AUTH-04)
- [ ] RBAC enforced server-side (FR-AUTH-05)
- [ ] Manual transaction generation works (FR-TXN-02)
- [ ] Automatic transaction simulation works and is bounded (FR-SIM-01/03)
- [ ] Customer transaction history maintained (FR-TXN-03)
- [ ] All five fraud detection rules work (FR-FD-01…05)
- [ ] Weighted risk scoring and classifications work (FR-RSK-01/02)
- [ ] High-risk simulated transactions are automatically blocked (FR-STS-02)
- [ ] Fraud alerts are generated (FR-ALR-01)
- [ ] Administrator dashboard works (FR-ADM-01…07)
- [ ] Customer dashboard works (FR-CDB-01…05)
- [ ] Fraud investigation workflow works (FR-INV-01…05)
- [ ] Fraud cases are persisted (FR-CAS-01/02)
- [ ] Detection rules are configurable (FR-CFG-01/02)
- [ ] Audit history is maintained (FR-AUD-01/02)

### Testing
- [ ] JUnit, Mockito and Spring Boot integration tests pass (NFR-TST-01)
- [ ] Security and fraud-detection tests pass, including edge cases listed in TECH_RULES §10.3
- [ ] SonarQube analysis completes and Quality Gate is enforced (DR-SNR-01/02)
- [ ] Postman API tests documented (NFR-TST-03)
- [ ] JMeter performance tests documented with measured results (NFR-PERF-01)

### DevOps
- [ ] GitHub repository complete (DR-GIT-01)
- [ ] Maven build works (DR-MVN-01)
- [ ] Jenkins pipeline executes successfully (DR-JEN-01)
- [ ] SonarScanner integration works (DR-SNR-01)
- [ ] Quality Gate failure prevents publishing (DR-JEN-02)
- [ ] Artifactory receives the JAR and it can be retrieved (DR-ART-01)

### Documentation
- [ ] PRD, TECH_RULES, DESIGN complete; todo reflects actual progress (DOC-01)
- [ ] README has setup and usage instructions (DOC-02)
- [ ] Project report prepared (DOC-03)
- [ ] Screenshots and testing evidence available (DOC-04)

### Optional
- [ ] Public deployment within free-tier limits (OPT-DEP-01)
- [ ] React component tests (OPT-TST-01)
- [ ] Email notifications documented as future enhancement (OPT-EML-01)

---

## 10. Future enhancements (documented only — do not implement)
Email/SMS/push notifications · explicit, authorized and audited **release of blocked transactions** · calibration of weights/thresholds with labelled data and false-positive analysis · ML-assisted scoring alongside the rule engine · refresh tokens/MFA/password reset · admin-managed admin accounts · profile editing · distributed processing only if a genuine, approved requirement emerges.

---

## 11. Team ownership and implementation handoff

**Ownership (equal effort, with YV and SK holding the core part).** Effort is balanced by estimated minutes (the exact figures are produced by `python docs/planning/next_task.py workload`):

| Member | Code | Core ownership | Additional ownership |
|---|---|---|---|
| Yashwant Vadhan | YV | **Core:** architecture, transaction pipeline, security/auth, simulation, integration | Phase gates, methodology & planning docs |
| Sushil Kumar | SK | **Core:** fraud rule engine, scoring, database schema/migrations, alerts, investigation, audit | Alert & investigation UI, security/env policy |
| Yaashwanth | YW | — | DevOps & CI/CD (Docker, Maven, Jenkins, SonarQube, Artifactory), admin analytics & admin UI |
| Vishal Khanna | VK | — | Quality engineering & delivery (test strategy, Postman, JMeter, React frontend foundation, customer UI, validation, README/screenshots) |

**Handoff to Antigravity.** These five documents are the **source of truth**. Antigravity must not re-interpret ambiguous requirements; it must follow the working protocol in TECH_RULES §17: use `python docs/planning/next_task.py next --member <CODE>` to receive exactly one eligible task (with its dependencies satisfied, owner available, highest priority), implement only that task, verify its acceptance criteria, then run `done`. Ambiguities are recorded in the Change & Decision Log at the end of `todo.md` and raised to the team — never silently resolved.

---

## Glossary
**Approved/Flagged/Blocked** — simulated transaction outcomes. **Normal/Suspicious/High-risk** — risk classifications. **Baseline** — a customer's approved-transaction history used for comparison. **Raw score** — uncapped sum of triggered weights. **Snapshot** — copy of the rule configuration used for an assessment. **Gate** — a phase-validation task that must complete before the next phase starts.
