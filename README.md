# Real-Time Fraud Detection and Transaction Monitoring System

A full-stack web application that screens **simulated** UPI and card transactions against five configurable fraud rules, produces an explainable weighted risk score, blocks high-risk transactions (simulated), raises alerts, and gives administrators a structured investigation workflow — delivered through an automated DevOps pipeline (Git, Maven, JUnit, SonarQube, Artifactory, Jenkins).

> **Project status: PLANNING COMPLETE — IMPLEMENTATION NOT STARTED.**
> Everything below describes the *planned* system. Nothing is built, tested, pipelined or deployed yet. This README is updated with real results as work completes (task `T8-005`).

| Area | Status |
|---|---|
| Requirements (PRD), design (DESIGN), technical rules (TECH_RULES), roadmap (todo) | Written (planning baseline) |
| Backend, database, frontend | Planned — not started |
| Unit / integration / API / performance tests | Planned — not started |
| Jenkins pipeline, SonarQube, Artifactory | Planned — not started |
| Public deployment | Optional — not planned to block anything |

## Problem statement
Digital payments can be abused, and a single global limit ignores how each customer normally behaves. Fraud teams need screening that reacts in real time, is configurable, can explain *why* a payment was flagged, and keeps a defensible investigation record.

## Project objectives
1. Build a working fraud-monitoring prototype with customer and administrator experiences.
2. Make every decision **explainable**: store the score, the triggered rules, the reasons and the configuration used.
3. Demonstrate a complete **DevOps lifecycle** with the mandatory tools, including proof that failed tests or a failed Quality Gate prevent publishing.
4. Keep the design honest: simulated data only, a rule-based indicator rather than a probability, and no unmeasured performance claims.

## Key features (planned)
* Customer registration and login; role-based access enforced on the server (public registration can never create an administrator).
* Transaction simulation: manual, configurable automatic runs (bounded), and eight fraud-scenario generators.
* Five configurable detection rules and a weighted 0–100 risk score with classification Normal / Suspicious / High-risk.
* Automatic status: Approved / Flagged / Blocked (kept separate from the risk classification).
* Alerts, in-app notifications, administrator investigation (notes, Under Investigation / Confirmed Fraud / False Positive, history) and persisted fraud cases.
* Administrator analytics, rule and threshold configuration, and an append-only audit log.
* Responsive, accessibility-oriented dashboards for both roles.

## Technology stack
| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot, Spring Security (JWT), Spring Data JPA/Hibernate, Maven, Flyway |
| Database | PostgreSQL |
| Frontend | React, TypeScript, Vite, Tailwind CSS, TanStack Query, Recharts |
| Quality | JUnit 5, Mockito, JaCoCo, SonarQube + SonarScanner, Postman, Apache JMeter |
| DevOps | Git/GitHub, Jenkins, JFrog Artifactory (OSS), Docker, Docker Compose |

Exact versions are pinned during task `T0-003` and recorded in [`TECH_RULES.md`](docs/planning/TECH_RULES.md).

## Architecture overview
A **modular monolith**: one Spring Boot application with logically separated modules and a clean `controller → service → repository` layering, plus a React single-page app. It is deliberately **not** a microservice system.

```
React SPA ──HTTPS/JSON + JWT──► Spring Boot modular monolith ──JDBC/Flyway──► PostgreSQL
Independent CI/CD plane (Docker Compose, local):  Jenkins → Maven → SonarQube (Quality Gate) → Artifactory
```

Details: module boundaries, processing pipeline, database schema and REST contract are in [`DESIGN.md`](docs/planning/DESIGN.md).

## Major application modules
`auth` · `customer` · `transaction` · `simulation` · `fraud` (rules) · `risk` (scoring) · `alert` · `investigation` · `analytics` · `audit` · `notification`.

## Fraud detection and risk scoring (planned design)
Each simulated transaction is screened synchronously by five independently configurable rules:

| Rule | Initial weight |
|---|---:|
| High-value transaction | 30 |
| Repeated transactions in a short period | 25 |
| Unusual spending compared with the customer's own history | 20 |
| Transaction from an unfamiliar location | 15 |
| Abnormally high transaction frequency | 10 |

`Risk score = min(100, sum of the weights of triggered rules)`. Initial classification: **0–29 Normal**, **30–59 Suspicious**, **60–100 High-risk**; initial status mapping: Normal → Approved, Suspicious → Flagged, High-risk → Blocked. Weights, rule parameters and thresholds are configurable by administrators; every assessment stores its score, triggered rules, reasons and configuration snapshot.

**Honest limits:** this is an explainable, low-latency, rule-based approach — not a trained machine-learning model. The score is an indicator, **not a probability of fraud**, and the initial weights are starting values that have **not** been validated against real fraud data.

## Customer and administrator roles
| Role | Can do |
|---|---|
| **Customer** | Register, log in, see a personal dashboard and transaction history, create manual and automatic simulated transactions, run fraud scenarios, see own alerts and notifications, view profile (read-only) |
| **Administrator** (provisioned only by a secure startup bootstrap) | Monitor all transactions and customers, review alerts, investigate and classify them, manage detection rules and thresholds, view analytics, fraud cases and audit logs |

## DevOps and CI/CD workflow (planned)
Local-only Docker Compose services: PostgreSQL, SonarQube, Artifactory OSS and Jenkins (bound to `127.0.0.1`, never exposed publicly). The Jenkins declarative pipeline has ten stages: checkout → tooling check → build → unit tests → integration tests and coverage check → reports → SonarQube analysis → Quality Gate → package → publish JAR to Artifactory. A failed build, test or Quality Gate stops the pipeline **before** publishing; this will be demonstrated and documented. Details: [`TECH_RULES.md` §14–15](docs/planning/TECH_RULES.md).

## Testing strategy (planned)
| Priority | Scope |
|---|---|
| **P0** | JUnit 5 and Mockito unit tests, Spring Boot integration tests on PostgreSQL, fraud-rule and scoring tests (boundary cases), authentication/authorization matrix, investigation-workflow tests, concurrency test, coverage targets (fraud + risk ≥ 90 %, overall ≥ 70 %), SonarQube Quality Gate |
| **P1** | Postman API collection, JMeter load tests (10/25/50 users), concurrent-simulation checks, database performance checks, end-to-end validation |
| **P2** | React component tests (Vitest + React Testing Library) |

## Measured performance (`NFR-PERF-01`, `T6-011` / `T6-013`)
Measured using Apache JMeter `5.6.3` (`tests/jmeter/fraud-detection-load-plan.jmx`) against Spring Boot `4.1.3` (`dev` profile, BCrypt cost `12`, HikariCP pool `10`) and PostgreSQL `17.12` (`frauddb`) on two single-host Windows 11 laptops:

- **Host A (`docs/evidence/jmeter-baseline-results.md`):** AMD Ryzen 7 7840HS (8C/16T), 15.3 GB RAM, Windows 11, Java `21.0.13.1+2`.
- **Host B (`docs/evidence/jmeter-load-results.md`):** Intel Core i7-10750H (6C/12T), 15.78 GiB RAM, Windows 11, Eclipse Temurin Java `21.0.12.1+1-LTS`.

| Load level (unique + same-customer) | Error rate | Overall avg (ms) | Overall p95 (ms) | Throughput (req/s) | `POST /customer/transactions` p95 (unique / same-customer) |
|---|---:|---:|---:|---:|---:|
| **10 users** (+5 same-customer) | 0.00% | 80.5–183.9 *(cold JVM on Host B)* | 299–514 *(cold JVM on Host B)* | 16.92–18.94 | 34–270 ms / 45–405 ms |
| **25 users** (+5 same-customer, warm) | 0.00% | 80.0–88.2 | 285–333 | 21.17–35.35 | 32–35 ms / 43–57 ms |
| **50 users** (+5–10 same-customer, warm) | 0.00% | 82.4–106.4 | 289–408 | 29.02–63.45 | 32–35 ms / 49–99 ms |

**Recorded target (`CD-010` / `CD-017`):** `p95 ≤ 450 ms` overall (including BCrypt-12 registration/login) and `p95 ≤ 100 ms` for `POST /api/v1/customer/transactions` at 25–50 virtual users with `< 1%` error rate on the documented local machine specifications. No throughput or latency claims are made beyond the measured 50-user single-host workload.

## Planned project structure
```
fraud-detection-system/
├── README.md
├── Jenkinsfile                      (planned)
├── .env.example                     (planned; placeholders only)
├── backend/                         Spring Boot application (planned)
├── frontend/                        React application (planned)
├── database/migrations/             Flyway SQL V1..V5 (planned)
├── infra/                           Docker Compose, Jenkins image, DB init (planned)
├── tests/postman/  tests/jmeter/    API and performance tests (planned)
└── docs/
    ├── planning/                    PRD.md, DESIGN.md, TECH_RULES.md, todo.md, next_task.py   (exist)
    ├── evidence/                    test reports, screenshots, pipeline proof (planned)
    └── report/                      project report (planned)
```

## Setup and execution
**Application setup is PENDING — there is nothing to run yet.** Planned steps once implemented (will be verified in task `T8-010` before this section is finalized):

1. Install Git, JDK 21, Node LTS and Docker Desktop (WSL2 on Windows). *(planned)*
2. Copy `.env.example` to `.env` and fill in strong values. *(planned)*
3. `docker compose --profile db up -d`, then add the `sonar`, `artifactory`, `jenkins` profiles as needed. *(planned)*
4. Backend: `cd backend && ./mvnw -B clean verify`, then run the application. *(planned)*
5. Frontend: `cd frontend && npm ci && npm run dev`. *(planned)*

### Planning helper that works today: `next_task.py`
Picks the next actionable implementation task from `docs/planning/todo.md` (Python 3, standard library only). Run from the repository root:

```
python docs/planning/next_task.py next --member YV     # recommended task, or why none is eligible
python docs/planning/next_task.py start T0-001         # claim a task
python docs/planning/next_task.py done T0-001 --evidence "what was verified" --confirm
python docs/planning/next_task.py availability SK UNAVAILABLE
python docs/planning/next_task.py reassign T3-004 --to YV --reason "SK on leave"
python docs/planning/next_task.py workload | requirements --unsatisfied | validate | selftest
```
It never recommends a task with incomplete dependencies or an unavailable owner, prefers P0 over P1 over P2, and never marks a task complete without evidence **and** `--confirm`. Full reference: [`todo.md`](docs/planning/todo.md) §1 and the header of the script.

## Screenshots
*Placeholders — to be added after implementation (`T8-001`, `T8-002`, `T8-003`).*

| Customer dashboard | Administrator overview | Alert investigation |
|---|---|---|
| _screenshot pending_ | _screenshot pending_ | _screenshot pending_ |

| Jenkins pipeline | SonarQube Quality Gate | Artifactory artifact |
|---|---|---|
| _screenshot pending_ | _screenshot pending_ | _screenshot pending_ |

## Deployment
*Placeholder.* Public deployment is **optional** (Phase 9) and will be attempted only if a suitable free hosting option exists. Live URL: _not deployed_.

## Future enhancements (documented only — not implemented)
Email notifications (in-app notifications are implemented; outbound email/SMTP delivery is a future enhancement only and is not implemented) · SMS/push notifications · audited release of blocked transactions · calibration of weights and thresholds with labelled data · ML-assisted scoring alongside the rule engine · refresh tokens, MFA and password reset · administrator-managed admin accounts · profile editing.

## Team
| Member | Focus |
|---|---|
| Yashwant Vadhan | Technical lead — core architecture, transaction pipeline, security framework, simulation, integration |
| Sushil Kumar | Fraud detection and scoring engine, database, investigation workflow, audit |
| Yaashwanth | DevOps and CI/CD — Docker, Maven, Jenkins, SonarQube, Artifactory, analytics |
| Vishal Khanna | Quality engineering and delivery — test strategy, Postman, JMeter, React frontend, validation |

## Academic project context
DevOps Laboratory project. All transactions are synthetic; no real payment gateway, card number or UPI identifier is used or stored. The project does not claim production banking-grade security or validated fraud-prediction accuracy. Planning documents: [PRD](docs/planning/PRD.md) · [DESIGN](docs/planning/DESIGN.md) · [TECH_RULES](docs/planning/TECH_RULES.md) · [todo](docs/planning/todo.md).
