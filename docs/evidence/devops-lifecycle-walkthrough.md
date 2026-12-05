# End-to-End DevOps Lifecycle Walkthrough (`T7-012`)

This document tracks each team member's end-to-end walkthrough across Git branch/PR/review, Jenkins build, SonarQube analysis/Quality Gate, and Artifactory publishing.

## 1. Yashwant Vadhan (`YV`) — Completed

- **Branch / PR / Review:** Branch `docs/T7-012-yv-walkthrough` → PR #3 (`https://github.com/Yashwant-Vadhan/Real-Time-Fraud-Detection-and-Transaction-Monitoring-System/pull/3`, reviewed and merged to `main`)
- **Commits / Changes on `main`:** `4f36d03` (`T1-017`), `01f0c62` (`T4-012`), `c34b262` (`T5-021`), `53eea09` (`T6-019`), `9a8a62d` (`T7-010`), `5d1fa8c` (`T7-007`), `83c2d73` (`T7-008`), `8fe72e7` (`T7-009`), `8d8cc72` (`T7-011`)
- **Jenkins Build:** `fraud-detection-pipeline` `#53` (`SUCCESS`, all 10 stages green)
- **SonarQube Result:** Project `fraud-detection-system` at `http://localhost:9000/dashboard?id=fraud-detection-system` with `Fraud Detection Gate` (`coverage: 89.6%`, Quality Gate `OK`)
- **Artifactory Artifact:** `fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261205.134624-6.jar` (SHA-256 `de747282114de76d1eabda19145a2507565cfc560551e1fff5a988a989b4e4da`)
- **Observations:**
  1. Stages 1–6 verify SHA-256 Git checkout, tooling/DB/Sonar/Artifactory reachability, Maven compilation, Surefire unit tests, Failsafe integration tests, and JaCoCo coverage thresholds (`≥ 90%` fraud/risk, `≥ 70%` overall).
  2. Stages 7–8 run `sonar:sonar` and block publishing via `waitForQualityGate abortPipeline: true` if `Fraud Detection Gate` fails (verified in `#50`).
  3. Stages 9–10 package the Spring Boot JAR + `.sha256` and deploy to `fraud-detection-maven-local` using least-privilege `deployer` credentials.

## 2. Sushil Kumar (`SK`) — Completed

- **Commits / Branch on `main`:** `d027854` (`T8-008`), `c2c2b18` (`T8-009`), `17494cb` (`AuthorizationMatrixIT` fix), `17e051c` (Jenkins Sonar credentials persistence), branch `docs/T7-012-sk-walkthrough`
- **Jenkins Build:** `fraud-detection-pipeline` `#9` (`SUCCESS`, all 10 stages green, `217s`, JaCoCo `94.35%` line coverage)
- **SonarQube Result:** Project `fraud-detection-system` at `http://localhost:9000/dashboard?id=fraud-detection-system` with `Fraud Detection Gate` (`OK`, `89.4%` coverage, `0` open issues, `0` bugs/vulnerabilities)
- **Artifactory Artifact:** `fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261205.102028-1.jar`
- **Observations:**
  1. Stages 1–6 clone the SHA-256 Git repo via CLI `git` (`CD-015`), verify PostgreSQL/SonarQube/Artifactory reachability, compile, run `140` unit + `144` PostgreSQL integration tests, and enforce JaCoCo gates (`>= 90%` `fraud`/`risk`, `>= 70%` overall).
  2. Stages 7–8 execute `sonar:sonar` and enforce `Fraud Detection Gate` via `waitForQualityGate abortPipeline: true`, blocking packaging/publishing if any gate condition or Blocker/Critical finding fails.
  3. Stages 9–10 package the Spring Boot JAR + `.sha256` checksum, archive reports/artifacts, and deploy to `fraud-detection-maven-local` using least-privilege `deployer` credentials (`infra/jenkins/maven-settings.xml`).

## 3. Vishal Khanna (`VK`) — Pending

- **Branch / PR / Review:** _Pending `VK` PR & review_
- **Jenkins Build:** _Pending_
- **SonarQube Result:** _Pending_
- **Artifactory Artifact:** _Pending_
- **Observations:** _Pending_
