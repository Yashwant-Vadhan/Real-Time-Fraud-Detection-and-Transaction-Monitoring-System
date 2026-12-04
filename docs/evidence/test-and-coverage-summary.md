# Test and Coverage Reporting Summary (`T6-003`)

**Measured Commit:** `c543b00` (`T6-001: Enforce JaCoCo coverage thresholds in pom.xml`)  
**Command Run:** `./mvnw.cmd -B -ntp clean verify` (in `backend/`, with PostgreSQL `frauddb_test`)  
**Date:** 2026-12-04

---

## 1. Standardized Report Paths (Jenkins-Readable)

| Report Type | Artifact / Directory | Jenkins Integration |
|---|---|---|
| Unit tests (Maven Surefire `3.5.6`) | `backend/target/surefire-reports/` (`TEST-*.xml`, `*.txt`) | `junit 'backend/target/surefire-reports/*.xml'` |
| Integration tests (Maven Failsafe `3.5.6`) | `backend/target/failsafe-reports/` (`TEST-*.xml`, `failsafe-summary.xml`) | `junit 'backend/target/failsafe-reports/*.xml'` |
| JaCoCo exec binary (`0.8.16`) | `backend/target/jacoco.exec` | Merged across Surefire + Failsafe (`append=true`) |
| JaCoCo XML / CSV / HTML (`0.8.16`) | `backend/target/site/jacoco/jacoco.xml`, `jacoco.csv`, `index.html` | `jacoco(execPattern: 'backend/target/jacoco.exec')` & SonarQube `sonar.coverage.jacoco.xmlReportPaths` |

---

## 2. Measured Test Counts (`./mvnw.cmd -B -ntp clean verify`)

| Suite | Tests | Failures | Errors | Skipped | Status |
|---|---|---|---|---|---|
| Surefire (Unit Tests) | 140 | 0 | 0 | 0 | PASS |
| Failsafe (Integration Tests) | 141 | 0 | 0 | 0 | PASS |
| **Total Backend** | **281** | **0** | **0** | **0** | **BUILD SUCCESS** |

---

## 3. Measured JaCoCo Line Coverage

| Scope | Covered / Total Lines | Line Coverage | Required Threshold (`pom.xml`) | Status |
|---|---|---|---|---|
| Overall (`backend/target/site/jacoco/jacoco.csv`) | 3,270 / 3,469 | **94.26%** | >= 70.00% (`check-overall`) | PASS |
| `com.frauddetection.fraud.*` | 497 / 535 | **92.90%** | >= 90.00% (`check-fraud-package`) | PASS |
| `com.frauddetection.risk.*` | 276 / 286 | **96.50%** | >= 90.00% (`check-risk-package`) | PASS |
