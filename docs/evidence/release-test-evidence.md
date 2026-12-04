# Release Test & Coverage Evidence (`T8-004`)

- **Verified Code Commit:** `aae6113` (`T6-020: pass Phase 6 testing and SonarQube gate`; claim commit `dcd368d`)
- **Verification Date:** `2026-12-04`
- **Verification Command (Backend):** `./mvnw -B -ntp clean verify` against PostgreSQL `17.12` (`frauddb_test`) on Eclipse Temurin JDK `21.0.12.1+1-LTS`
- **Verification Command (Frontend):** `npm test` (Vitest `5.1.2` + React Testing Library + `jsdom`)

---

## 1. Automated Test Execution Summary

| Test Layer | Tool / Runner | Suites / Classes | Tests Run | Failures | Errors | Skipped | Duration |
|---|---|---:|---:|---:|---:|---:|---:|
| **Backend Unit Tests (`*Test`)** | Maven Surefire `3.5.6` / JUnit 6 | 51 | 140 | 0 | 0 | 0 | 13.22 s |
| **Backend Integration Tests (`*IT`)** | Maven Failsafe `3.5.6` / PostgreSQL `17.12` | 58 | 142 | 0 | 0 | 0 | 80.72 s |
| **Backend Total** | `./mvnw -B -ntp clean verify` | **109** | **282** | **0** | **0** | **0** | **93.94 s** |
| **Frontend Component & Routing Tests** | Vitest `5.1.2` + React Testing Library (`T6-018`) | 4 | 17 | 0 | 0 | 0 | 7.98 s |
| **Combined Automated Tests** | Backend + Frontend | **113** | **299** | **0** | **0** | **0** | — |

---

## 2. JaCoCo Code Coverage Summary (`jacoco-maven-plugin 0.8.16`)

Raw class-level CSV export stored at [`docs/evidence/jacoco-coverage.csv`](jacoco-coverage.csv).

### Enforced Coverage Gates (`TECH_RULES §10.4` / `DR-TST-01`)

| Scope | Covered Lines | Total Lines | Line Coverage | Enforced Threshold | Gate Result |
|---|---:|---:|---:|---:|---|
| **Overall Bundle (`fraud-detection-backend`)** | 3,355 | 3,557 | **94.32%** | >= 70.00% | **PASS** |
| **`com.frauddetection.fraud..`** | 497 | 535 | **92.90%** | >= 90.00% | **PASS** |
| **`com.frauddetection.risk..`** | 276 | 286 | **96.50%** | >= 90.00% | **PASS** |

### Overall Bundle Counters (221 Analyzed Classes)

| Metric | Covered | Total | Coverage |
|---|---:|---:|---:|
| **Instruction** | 15,819 | 16,814 | **94.08%** |
| **Line** | 3,355 | 3,557 | **94.32%** |
| **Branch** | 710 | 978 | **72.60%** |
| **Complexity** | 1,029 | 1,318 | **78.07%** |
| **Method** | 763 | 819 | **93.16%** |
| **Class** | 221 | 221 | **100.00%** |

---

## 3. Completed P1 & Quality Gate Evidence Index

All P1 verification tasks completed prior to release are archived under `docs/evidence/`:

| Task | Scope | Evidence File(s) | Key Result |
|---|---|---|---|
| `T6-002` | Coverage gap analysis & `TECH_RULES §10.3` traceability | `docs/evidence/coverage-gap-and-10.3-traceability.md` | All §10.3 edge cases mapped and verified |
| `T6-004`–`T6-006` | SonarQube analysis, `Fraud Detection Gate`, findings resolution | `docs/evidence/sonarqube-local-analysis.md`, `docs/evidence/sonarqube-quality-gate.md`, `docs/evidence/sonarqube-findings-resolution.md` | Quality Gate **PASSED**, 0 Blocker/Critical |
| `T6-007` | Security review checklist | `docs/evidence/security-review-checklist.md` | Completed with 0 open high/critical items |
| `T6-008`–`T6-009` | Postman collection & Newman API run (P1) | `tests/postman/fraud-detection.postman_collection.json`, `docs/evidence/postman-run-summary.json` | Full module API suite passed |
| `T6-010`–`T6-011` | JMeter 10 / 25 / 50 virtual-user load & concurrency runs (P1) | `tests/jmeter/fraud-detection-load-plan.jmx`, `docs/evidence/jmeter-baseline-results.md`, `docs/evidence/jmeter-load-results.md` | 0.00% error across 10/25/50 users; warm 25-user `p95 = 285 ms` (`35 ms` unique POST / `57 ms` same-customer POST) |
| `T6-012` | Concurrent auto-simulation & clean shutdown (P1) | `docs/evidence/concurrent-simulation-and-shutdown.md` | Verified deterministic bounds & clean `@PreDestroy` stop |
| `T6-014` | Database `EXPLAIN ANALYZE` on 100k rows (P1) | `docs/evidence/db-explain-analyze.md` | Composite indexes verified; no V6 migration needed |
| `T6-015` | End-to-end browser workflow checklist (P1) | `docs/evidence/e2e-workflow-validation.md` | Full customer + admin workflow validated |
| `T6-016` | Module boundary & DAG review | `docs/evidence/module-boundary-review.md` | Strict package boundaries enforced |
| `T6-020` | Phase 6 testing & SonarQube gate | `docs/evidence/phase-6-gate.md` | Gate **PASSED** |
