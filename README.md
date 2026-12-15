# Real-Time Fraud Detection and Transaction Monitoring System

A full-stack web application that screens **simulated** UPI and card transactions against five configurable fraud rules, produces an explainable weighted risk score, blocks high-risk transactions (simulated), raises alerts, and gives administrators a structured investigation workflow — delivered through an automated DevOps pipeline (Git, Maven, JUnit, SonarQube, Artifactory, Jenkins).

> **Project status: IMPLEMENTED & VERIFIED (Phases 0–7 complete; Phase 8 evidence & documentation in finalization).**
> Every feature, test suite, performance measurement, and CI/CD pipeline claim below is backed by recorded evidence in [`docs/evidence/`](docs/evidence/).

| Area | Status | Evidence |
|---|---|---|
| Requirements (PRD), design (DESIGN), technical rules (TECH_RULES), roadmap (todo) | Completed baseline + approved change log (`CD-001`–`CD-017`) | [`docs/planning/`](docs/planning/) |
| Backend, database (`V1..V6`), frontend | Implemented (`main`) | [`backend/`](backend/), [`frontend/`](frontend/), [`database/migrations/`](database/migrations/) |
| Unit / integration / API / performance / component tests | Verified (`146` unit + `144` ITs, `94.32%` JaCoCo line coverage, `9` Vitest files / `27` tests, Postman/Newman, JMeter 10/25/50 users) | [`docs/evidence/release-test-evidence.md`](docs/evidence/release-test-evidence.md) |
| Jenkins pipeline, SonarQube, Artifactory | Verified (`fraud-detection-pipeline` `#80` green, `Fraud Detection Gate` `OK` at `89.6%`, failure gates `T7-007` & `T7-008` proven) | [`docs/evidence/devops-evidence-capture.md`](docs/evidence/devops-evidence-capture.md) |
| Public deployment (Phase 9, P2) | `NO-GO` (`CD-016`) — local Docker Compose + Spring Boot + Vite delivery | [`docs/planning/todo.md`](docs/planning/todo.md) |

## Problem statement
Digital payments can be abused, and a single global limit ignores how each customer normally behaves. Fraud teams need screening that reacts in real time, is configurable, can explain *why* a payment was flagged, and keeps a defensible investigation record.

## Project objectives
1. Build a working fraud-monitoring prototype with customer and administrator experiences.
2. Make every decision **explainable**: store the score, the triggered rules, the reasons and the configuration used.
3. Demonstrate a complete **DevOps lifecycle** with the mandatory tools, including proof that failed tests or a failed Quality Gate prevent publishing.
4. Keep the design honest: simulated data only, a rule-based indicator rather than a probability, and no unmeasured performance claims.

## Key features
* Customer registration and login; role-based access enforced on the server (public registration can never create an administrator; disabled accounts are rejected on every request).
* Transaction simulation: manual, configurable automatic runs (bounded), and eight fraud-scenario generators.
* Five configurable detection rules and a weighted 0–100 risk score with classification Normal / Suspicious / High-risk.
* Automatic status: Approved / Flagged / Blocked (kept separate from the risk classification).
* Alerts, in-app notifications, administrator investigation (notes, Under Investigation / Confirmed Fraud / False Positive, history), persisted fraud cases, and customer enable/disable controls.
* Administrator analytics, rule and threshold configuration, and an append-only audit log.
* Responsive, accessibility-oriented dashboards for both roles.

## Technology stack
| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot `4.1.3`, Spring Security (JWT), Spring Data JPA/Hibernate, Maven, Flyway |
| Database | PostgreSQL `17.12` |
| Frontend | React, TypeScript, Vite, Tailwind CSS, TanStack Query, Recharts |
| Quality | JUnit, Mockito, JaCoCo `0.8.16`, SonarQube Community `26.11` + SonarScanner, Postman/Newman, Apache JMeter `5.6.3`, Vitest `5.1.2` + React Testing Library |
| DevOps | Git/GitHub, Jenkins `2.580.3-lts-jdk21`, JFrog Artifactory OSS, Docker, Docker Compose |

## Architecture overview
A **modular monolith**: one Spring Boot application with logically separated modules and a clean `controller → service → repository` layering, plus a React single-page app. It is deliberately **not** a microservice system.

```
React SPA ──HTTP/JSON + JWT──► Spring Boot modular monolith ──JDBC/Flyway──► PostgreSQL
Independent CI/CD plane (Docker Compose, local):  Jenkins → Maven → SonarQube (Quality Gate) → Artifactory
```

Details: module boundaries, processing pipeline, database schema and REST contract are in [`DESIGN.md`](docs/planning/DESIGN.md).

## Major application modules
`auth` · `customer` · `transaction` · `simulation` · `fraud` (rules) · `risk` (scoring) · `alert` · `investigation` · `analytics` · `audit` · `notification`.

## Fraud detection and risk scoring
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
| **Administrator** (provisioned only by a secure startup bootstrap) | Monitor all transactions and customers, enable/disable customer accounts, review alerts, investigate and classify them, manage detection rules and thresholds, view analytics, fraud cases and audit logs |

## DevOps and CI/CD workflow
Local-only Docker Compose services (`infra/docker-compose.yml`): PostgreSQL, SonarQube, Artifactory OSS and Jenkins (bound to `127.0.0.1`, never exposed publicly). The Jenkins declarative [`Jenkinsfile`](Jenkinsfile) runs 10 mandatory stages plus an optional non-blocking frontend CI stage:

`Checkout` → `Verify tooling` → `Build` → `Unit tests` → `Integration tests & coverage check` → `Coverage & test reports` → `SonarQube analysis` → `Quality Gate` → `Package` → `Publish to Artifactory` → `Frontend CI (optional)`.

A failed build, test (`T7-007`), or Quality Gate (`T7-008`) aborts the pipeline **before** packaging and publishing. Details: [`TECH_RULES.md` §14–15](docs/planning/TECH_RULES.md), [`docs/evidence/devops-evidence-capture.md`](docs/evidence/devops-evidence-capture.md).

## Testing and verification summary
| Scope | Result | Evidence |
|---|---|---|
| **Backend unit & integration** | `140` unit + `142` ITs (`282` total at `T8-004`; `146` unit + `144` ITs in Jenkins `#78`/`#80`); JaCoCo `94.32%` overall (`92.90%` `fraud..`, `96.50%` `risk..`) | [`docs/evidence/release-test-evidence.md`](docs/evidence/release-test-evidence.md) |
| **SonarQube Quality Gate** | `Fraud Detection Gate` **`OK`** (`89.6%` coverage, `0` bugs, `0` code smells, `0` security hotspots) | [`docs/evidence/sonarqube-quality-gate.md`](docs/evidence/sonarqube-quality-gate.md) |
| **API & DB checks** | Postman/Newman collection passed; `EXPLAIN ANALYZE` on 100k rows verified | [`docs/evidence/db-explain-analyze.md`](docs/evidence/db-explain-analyze.md) |
| **Frontend tests** | `9` Vitest files, `27/27` tests passed + `eslint .` + `tsc -b && vite build` | [`docs/evidence/clean-clone-setup-verification.md`](docs/evidence/clean-clone-setup-verification.md) |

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

## Project structure
```
fraud-detection-system/
├── README.md
├── Jenkinsfile                      10-stage CI/CD pipeline + optional Frontend CI
├── next_task.py                     task/roadmap CLI helper
├── .env.example                     environment variable template (placeholders only)
├── backend/                         Spring Boot 4.1.3 modular monolith (Java 21, Maven)
├── frontend/                        React + TypeScript + Vite SPA
├── database/migrations/             Flyway SQL V1..V6
├── infra/                           Docker Compose, Jenkins image, DB init, setup docs
├── tests/postman/  tests/jmeter/    API collection and JMeter load plan
└── docs/
    ├── planning/                    PRD.md, DESIGN.md, TECH_RULES.md, todo.md
    ├── infra/                       HOST_SETUP, JENKINS_SETUP, SONARQUBE_SETUP, ARTIFACTORY_SETUP, SECRETS_POLICY
    ├── evidence/                    test reports, screenshots, JMeter/Sonar/Jenkins/Artifactory proof
    └── report/                      project report chapters
```

## Setup and execution (verified by `T8-010`)
1. **Prerequisites:** Git, JDK 21+ (`JAVA_HOME` set), Node.js LTS, and Docker Desktop (WSL2 on Windows). On Windows, stop any local PostgreSQL service using port `5432` (e.g., `Stop-Service postgresql-x64-17`) before starting Docker PostgreSQL.
2. **Configure environment:** Copy `.env.example` to `.env` at the repository root and replace every `CHANGE_ME` with strong values.
3. **Start infrastructure:**
   ```powershell
   docker compose -f infra/docker-compose.yml --env-file .env --profile db up -d --wait
   ```
   Add `--profile sonar --profile artifactory --profile jenkins` when running the CI/CD plane.
4. **Build, test, and run the backend:** Load `.env` variables (including `FRAUD_TEST_DB_PASSWORD` for integration tests and `SPRING_DATASOURCE_*`, `APP_JWT_SECRET`, `APP_BOOTSTRAP_ADMIN_*` for runtime), then from `backend/`:
   ```powershell
   .\mvnw.cmd -B -ntp clean verify      # Linux/macOS: ./mvnw -B -ntp clean verify
   .\mvnw.cmd -B -ntp spring-boot:run   # or java -jar target/fraud-detection-backend-1.0.0-SNAPSHOT.jar
   ```
5. **Test and run the frontend:** From `frontend/`:
   ```powershell
   npm ci
   npm run lint
   npm test
   npm run build
   npm run dev
   ```

### Planning helper: `next_task.py`
Picks the next actionable task from `docs/planning/todo.md` (Python 3, standard library only). Run from the repository root:

```powershell
python next_task.py next --todo docs/planning/todo.md --member YV
python next_task.py start T8-005 --todo docs/planning/todo.md
python next_task.py done T8-005 --todo docs/planning/todo.md --evidence "what was verified" --confirm
python next_task.py availability SK UNAVAILABLE --todo docs/planning/todo.md
python next_task.py reassign T3-004 --to YV --todo docs/planning/todo.md --reason "SK on leave"
python next_task.py workload --todo docs/planning/todo.md
python next_task.py selftest
```
It never recommends a task with incomplete dependencies or an unavailable owner, prefers P0 over P1 over P2, and never marks a task complete without evidence **and** `--confirm`. Full reference: [`todo.md`](docs/planning/todo.md) §1 and the header of `next_task.py`.

## Screenshots and evidence
| Customer overview | Administrator overview | Transaction simulator |
|---|---|---|
| ![Customer overview](docs/evidence/screenshots/customer-overview.png) | ![Administrator overview](docs/evidence/Admin%20Interface/Overview_1.jpeg) | ![Customer simulator](docs/evidence/screenshots/customer-simulator.png) |

| Customer transactions & drawer | Admin detection rules | Admin audit logs |
|---|---|---|
| ![Customer transactions](docs/evidence/screenshots/customer-transactions-drawer.png) | ![Detection rules](docs/evidence/Admin%20Interface/Detection%20Rules.jpeg) | ![Audit logs](docs/evidence/Admin%20Interface/Audit%20logs.jpeg) |

* Full screenshot sets: [`docs/evidence/screenshots/`](docs/evidence/screenshots/), [`docs/evidence/Customer Interface/`](docs/evidence/Customer%20Interface/), and [`docs/evidence/Admin Interface/`](docs/evidence/Admin%20Interface/).
* DevOps pipeline, SonarQube Quality Gate, and Artifactory proof: [`docs/evidence/devops-evidence-capture.md`](docs/evidence/devops-evidence-capture.md).

## Deployment
Public deployment (Phase 9, P2) was evaluated in `T9-001` and recorded as **`NO-GO`** in [`CD-016`](docs/planning/todo.md) due to free-tier spin-down/cold-start and database expiry limits. Live URL: _not deployed publicly — local Docker Compose + Spring Boot + Vite execution_.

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
