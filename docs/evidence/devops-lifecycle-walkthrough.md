# End-to-End DevOps Lifecycle Walkthrough (`T7-012`)

This document tracks each team member's end-to-end walkthrough across Git branch/PR/review, Jenkins build, SonarQube analysis/Quality Gate, and Artifactory publishing.

## 1. Yashwant Vadhan (`YV`) — Completed

- **Commits / Changes on `main`:** `4f36d03` (`T1-017`), `01f0c62` (`T4-012`), `c34b262` (`T5-021`), `53eea09` (`T6-019`), `9a8a62d` (`T7-010`), `5d1fa8c` (`T7-007`), `83c2d73` (`T7-008`), `8fe72e7` (`T7-009`), `8d8cc72` (`T7-011`)
- **Jenkins Build:** `fraud-detection-pipeline` `#53` (`SUCCESS`, all 10 stages green)
- **SonarQube Result:** Project `fraud-detection-system` at `http://localhost:9000/dashboard?id=fraud-detection-system` with `Fraud Detection Gate` (`coverage: 89.6%`, Quality Gate `OK`)
- **Artifactory Artifact:** `fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261205.134624-6.jar` (SHA-256 `de747282114de76d1eabda19145a2507565cfc560551e1fff5a988a989b4e4da`)
- **Observations:**
  1. Stages 1–6 verify SHA-256 Git checkout, tooling/DB/Sonar/Artifactory reachability, Maven compilation, Surefire unit tests, Failsafe integration tests, and JaCoCo coverage thresholds (`≥ 90%` fraud/risk, `≥ 70%` overall).
  2. Stages 7–8 run `sonar:sonar` and block publishing via `waitForQualityGate abortPipeline: true` if `Fraud Detection Gate` fails (verified in `#50`).
  3. Stages 9–10 package the Spring Boot JAR + `.sha256` and deploy to `fraud-detection-maven-local` using least-privilege `deployer` credentials.

## 2. Sushil Kumar (`SK`) — Pending

- **Branch / PR / Review:** _Pending `SK` PR & review_
- **Jenkins Build:** _Pending_
- **SonarQube Result:** _Pending_
- **Artifactory Artifact:** _Pending_
- **Observations:** _Pending_

## 3. Vishal Khanna (`VK`) — Pending

- **Branch / PR / Review:** _Pending `VK` PR & review_
- **Jenkins Build:** _Pending_
- **SonarQube Result:** _Pending_
- **Artifactory Artifact:** _Pending_
- **Observations:** _Pending_
