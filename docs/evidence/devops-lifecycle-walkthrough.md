# End-to-End DevOps Lifecycle Walkthrough (`T7-012`)

This document tracks each team member's end-to-end walkthrough across Git branch/PR/review, Jenkins build, SonarQube analysis/Quality Gate, and Artifactory publishing. VK's PR #1 (`18f5ab0`) and SK's PR #2 (`3dd4d45`) are merged with post-merge `main` builds verified; **`T7-012` remains `IN_PROGRESS` until YV's open PR #3 is merged into `main` so all three rows hold merged PR links.**

## Summary Status

| Member | Status | Branch / PR / Commits | Jenkins Build | SonarQube Result | Artifactory Artifact |
|---|---|---|---|---|---|
| **Yashwant Vadhan (`YV`)** | Recorded (`main`) | Commits `4f36d03`..`8d8cc72` on `main` | `fraud-detection-pipeline` `#53` (`SUCCESS`) | `Fraud Detection Gate` `OK` (`89.6%`) | `fraud-detection-maven-local/.../fraud-detection-backend-1.0.0-20261205.134624-6.jar` |
| **Sushil Kumar (`SK`)** | Recorded (`main`) | Branch `docs/T7-012-sk-walkthrough`; commits `d027854`, `c2c2b18`, `17494cb`, `17e051c` | `fraud-detection-pipeline` `#9` (`SUCCESS`, `217s`) | `Fraud Detection Gate` `OK` (`89.4%`, `0` issues) | `fraud-detection-maven-local/.../fraud-detection-backend-1.0.0-20261205.102028-1.jar` |
| **Vishal Khanna (`VK`)** | Completed | PR #1: https://github.com/Yashwant-Vadhan/Real-Time-Fraud-Detection-and-Transaction-Monitoring-System/pull/1 (`docs/T7-012-vk-walkthrough`, merged on `origin/main` by `YV` at `18f5ab0`) | Post-merge `main` `#27` (`SUCCESS`, `223.0 s`, commit `3dd4d45`); pre-merge record: branch `#18` (`SUCCESS`, `145.5 s`), `main` `#16` (`SUCCESS`, `213.7 s`) | Post-merge `main` `#27`: `Fraud Detection Gate` `OK` (`89.6%`, `0` new violations, CE task `0d5e19b4-2092-42a2-9cd6-191a8148581b`); pre-merge record: branch `#18` skipped (`CD-008`), `main` `#16` `OK` (`89.6%`) | Post-merge `main` `#27`: `fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261206.155036-10.jar` (`HEAD 200`, SHA-256 `27033cf8d47246864ef21bf7072d5fc01e0e97a7d786a7e2ec00ac969d77a117`); pre-merge record: branch `#18` skipped (`DR-JEN-02`), `main` `#16` `fraud-detection-backend-1.0.0-20261205.153237-2.jar` |

---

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

---

## 2. Sushil Kumar (`SK`) — Completed

- **Commits / Branch on `main`:** `d027854` (`T8-008`), `c2c2b18` (`T8-009`), `17494cb` (`AuthorizationMatrixIT` fix), `17e051c` (Jenkins Sonar credentials persistence), branch `docs/T7-012-sk-walkthrough`
- **Pull Request:** [#2](https://github.com/Yashwant-Vadhan/Real-Time-Fraud-Detection-and-Transaction-Monitoring-System/pull/2) (`docs/T7-012-sk-walkthrough` -> `main`)
- **Jenkins Build:** `fraud-detection-pipeline` `#9` (`SUCCESS`, all 10 stages green, `217s`, JaCoCo `94.35%` line coverage)
- **SonarQube Result:** Project `fraud-detection-system` at `http://localhost:9000/dashboard?id=fraud-detection-system` with `Fraud Detection Gate` (`OK`, `89.4%` coverage, `0` open issues, `0` bugs/vulnerabilities)
- **Artifactory Artifact:** `fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261205.102028-1.jar`
- **Observations:**
  1. Stages 1–6 clone the SHA-256 Git repo via CLI `git` (`CD-015`), verify PostgreSQL/SonarQube/Artifactory reachability, compile, run `140` unit + `144` PostgreSQL integration tests, and enforce JaCoCo gates (`>= 90%` `fraud`/`risk`, `>= 70%` overall).
  2. Stages 7–8 execute `sonar:sonar` and enforce `Fraud Detection Gate` via `waitForQualityGate abortPipeline: true`, blocking packaging/publishing if any gate condition or Blocker/Critical finding fails.
  3. Stages 9–10 package the Spring Boot JAR + `.sha256` checksum, archive reports/artifacts, and deploy to `fraud-detection-maven-local` using least-privilege `deployer` credentials (`infra/jenkins/maven-settings.xml`).

---

## 3. Vishal Khanna (`VK`) — Completed

- **Branch / PR / Review:** Branch `docs/T7-012-vk-walkthrough` (`339465e`..`9d826cc`, adding [`docs/evidence/vk-devops-walkthrough-note.md`](vk-devops-walkthrough-note.md)) — Pull Request https://github.com/Yashwant-Vadhan/Real-Time-Fraud-Detection-and-Transaction-Monitoring-System/pull/1 reviewed and merged into `origin/main` (`Yashwant-Vadhan:main`) by `YV` at `18f5ab0` (`2026-12-06T15:40:51Z`).
- **Jenkins Build:**
  - **Post-merge `main` build:** `fraud-detection-pipeline` `#27` (`http://127.0.0.1:8090/job/fraud-detection-pipeline/27/`, **`SUCCESS`**, `223.0 s` / `222,965 ms`, built `origin/main` commit `3dd4d45` containing merged PR #1 `18f5ab0` and PR #2 `3dd4d45`) — all 11 stages green (`146` Surefire unit tests, `144` PostgreSQL Failsafe ITs, all 3 JaCoCo checks met, SonarQube analysis + Quality Gate `OK`, JAR + `.sha256` packaged and published to Artifactory, optional Stage 11 Frontend CI `npm ci` + `npm run lint` + Vitest `9` files / `27` tests + Vite build `690 ms`).
  - **Pre-merge record — branch build:** `fraud-detection-pipeline` `#18` (`http://127.0.0.1:8090/job/fraud-detection-pipeline/18/`, **`SUCCESS`**, `145.5 s`) — Stages 1–6, 9, and 11 passed (`146` unit tests, `144` PostgreSQL ITs, all 3 JaCoCo checks met, JAR + `.sha256` packaged, optional Stage 11 Frontend CI `npm ci` + `lint` + Vite build `646 ms` + Vitest `9` files / `27` tests); Stages 7/8/10 skipped on feature branch per `CD-008` / `DR-JEN-02`.
  - **Pre-merge record — `main` baseline:** `fraud-detection-pipeline` `#16` (`SUCCESS`, `213.7 s`, all 11 stages green).
- **SonarQube Result:**
  - **Post-merge `main` (`#27`):** Project `fraud-detection-system` (`http://localhost:9000/dashboard?id=fraud-detection-system`, CE task `0d5e19b4-2092-42a2-9cd6-191a8148581b`) passed `Fraud Detection Gate` **`OK`** (`coverage: 89.6%`, `new_reliability_rating=1`, `new_security_rating=1`, `new_maintainability_rating=1`, `new_violations=0`).
  - **Pre-merge record (`#16`):** `Fraud Detection Gate` **`OK`** (`coverage: 89.6%`, `new_reliability_rating=1`, `new_security_rating=1`, `new_maintainability_rating=1`, `new_violations=0`).
- **Artifactory Artifact:**
  - **Post-merge `main` (`#27`):** `fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261206.155036-10.jar` (`HEAD HTTP 200`, `61,845,140` bytes, SHA-256 `27033cf8d47246864ef21bf7072d5fc01e0e97a7d786a7e2ec00ac969d77a117` verified matching Jenkins `#27` archived `.sha256`; deployed via least-privilege `deployer` credential).
  - **Pre-merge record (`#16`):** `fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261205.153237-2.jar` (retained untouched).
- **Observations:** Recorded in full across all 11 stages in [`docs/evidence/vk-devops-walkthrough-note.md`](vk-devops-walkthrough-note.md).
