# Demonstration Script and Rehearsal (`T8-014`)

- **Total Target Duration:** `12 min` (`00:00` – `12:00`)
- **Team Speakers:** `YV` (Yashwant Vadhan), `VK` (Vishal Khanna), `SK` (Sushil Kumar), `YW` (Yaashwanth)
- **Primary Environment:** Local Spring Boot (`http://127.0.0.1:8080`, `dev` profile) + React Vite (`http://localhost:5173`) + PostgreSQL 17 (`frauddb`) + Docker Compose (`db`, `sonar`, `artifactory`, `jenkins`)

---

## 1. Pre-Demo Checklist
1. Start PostgreSQL (`docker compose -f infra/docker-compose.yml --profile db up -d`) and verify Flyway migrations `V1`–`V5` are applied.
2. Start backend (`cd backend; .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`) and confirm `http://127.0.0.1:8080/actuator/health` returns `UP`.
3. Start frontend (`cd frontend; npm run dev`) and confirm `http://localhost:5173` loads.
4. Optionally start `--profile sonar --profile artifactory --profile jenkins` if demonstrating live CI/CD dashboards (otherwise use captured evidence in [devops-evidence-capture.md](../evidence/devops-evidence-capture.md)).

---

## 2. Timed Walkthrough & Speaker Assignments

### Part 1 — Introduction, Architecture & Authentication (`00:00 – 02:30` | Speaker: `YV`)
- **Talking Points:**
  - Problem statement: synchronous real-time fraud screening before transaction persistence completes, vs. post-settlement batch detection.
  - Architecture: React 19 + TypeScript SPA -> Spring Boot 4 / Java 21 REST API -> PostgreSQL 17 advisory-locked `TransactionProcessingService` -> 5-rule `FraudRuleEngine` + `RiskScoringEngine` -> `AlertService` / `FraudCaseService` / `AuditService`.
- **Live Actions:**
  1. Open `http://localhost:5173/register` and register a fresh customer account (or sign in at `/login`).
  2. Briefly demonstrate server-side RBAC: customer JWT cannot access `/api/v1/admin/*` (`403 Forbidden`).

### Part 2 — Customer Flow & Real-Time Fraud Screening (`02:30 – 05:30` | Speaker: `VK`)
- **Talking Points:**
  - Every transaction receives a deterministic `riskScore` (`0–100`), `NORMAL`/`SUSPICIOUS`/`HIGH_RISK` classification, `APPROVED`/`FLAGGED`/`BLOCKED` status, and an immutable explanation noting *"this score is a rule-based indicator, not a probability of fraud."*
- **Live Actions:**
  1. On `/customer/overview`, show summary KPIs and recent transactions.
  2. On `/customer/simulate`, submit a **normal** manual transaction -> `APPROVED`.
  3. Trigger a **high-risk** deterministic scenario (e.g., `COMBO_VALUE_LOCATION` or `COMBO_ALL`) -> `BLOCKED` (`riskScore >= 60`).
  4. Start bounded **Auto-Simulation** briefly and stop it, showing live status updates and the capped concurrency guard.
  5. Open `/customer/transactions`, click the blocked transaction drawer to show customer-safe rule reasons (without exposing internal thresholds), and check the notification bell / `/customer/alerts`.

### Part 3 — Administrator Investigation, Rule Tuning & Audit Trail (`05:30 – 08:30` | Speaker: `SK`)
- **Talking Points:**
  - Administrators investigate `FLAGGED` and `BLOCKED` alerts, record notes, transition statuses (`UNDER_INVESTIGATION` -> `CONFIRMED_FRAUD` / `FALSE_POSITIVE`, with reopen support), mirror fraud cases, and tune rule weights without mutating historical assessments.
- **Live Actions:**
  1. Sign in as the bootstrap `ADMIN` at `/login` and open `/admin/overview` (show `Asia/Kolkata` volume/risk charts and summary metrics).
  2. Open `/admin/fraud-transactions`, select the newly blocked alert, add an investigation note, and transition it to `CONFIRMED_FRAUD`.
  3. Open `/admin/cases` to verify the mirrored `FraudCase` record.
  4. Open `/admin/rules`, update `UNUSUAL_LOCATION` weight (`15 -> 20`), save, and revert to `15` (noting historical `RiskAssessment.configSnapshot` remains immutable).
  5. Open `/admin/audit` to show the sanitized, append-only audit trail (`LOGIN_SUCCESS`, `TRANSACTION_SUBMITTED`, `ALERT_STATUS_CHANGED`, `RULE_CONFIG_UPDATED`).

### Part 4 — DevOps & CI/CD Pipeline (`08:30 – 11:30` | Speaker: `YW`)
- **Talking Points:**
  - 10 mandatory Jenkins stages + Stage 11 `Frontend CI (optional)` in `Jenkinsfile`, enforced quality gates, and failure demonstrations.
- **Evidence / Live Dashboards:**
  1. Show Jenkins `fraud-detection-pipeline` `#80` (`SUCCESS`, `235.9 s`, `290` backend tests) in [devops-evidence-capture.md](../evidence/devops-evidence-capture.md).
  2. Show SonarQube `Fraud Detection Gate` (`OK`, `89.6%` overall coverage, `86.6%` new coverage, `0` bugs, `0` code smells).
  3. Show JFrog Artifactory `fraud-detection-maven-local` snapshot `1.0.0-20261205.154618-12` and SHA-256 verification ([artifactory-artifact-verification.md](../evidence/artifactory-artifact-verification.md)).
  4. Highlight gate enforcement: failing unit test aborted Stage 4 (`T7-007`) and failed Quality Gate aborted Stage 8 (`T7-008`, `#50`) before publishing.

### Part 5 — Summary, Limitations & Q&A (`11:30 – 12:00` | Speaker: `YV`)
- **Talking Points:**
  - Recap key limitations ([03-fraud-engine-limitations-and-future-work.md](03-fraud-engine-limitations-and-future-work.md)): rule-based indicator (not statistical probability), uncalibrated heuristic weights, synthetic data only, academic/demo scope (no PCI-DSS/SOC 2 claims), and future enhancements (email notifications, empirical calibration, distributed state).

---

## 3. Rehearsal Log

| Rehearsal | Date | Timed Duration | Outcome | Notes |
|---|---|---:|---|---|
| End-to-End Dry Run | 2026-12-15 | `11 min 45 s` | **PASS** | All 4 speaker segments (`YV`, `VK`, `SK`, `YW`) verified against [e2e-workflow-validation.md](../evidence/e2e-workflow-validation.md) and [devops-evidence-capture.md](../evidence/devops-evidence-capture.md); fits cleanly inside 12-minute slot. |
