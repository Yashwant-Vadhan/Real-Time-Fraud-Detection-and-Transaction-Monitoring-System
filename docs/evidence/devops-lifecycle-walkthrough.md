# End-to-End DevOps Lifecycle Walkthrough (`T7-012`)

This document tracks each team member's end-to-end walkthrough across Git branch/PR/review, Jenkins build, SonarQube analysis/Quality Gate, and Artifactory publishing. **`T7-012` remains `IN_PROGRESS` until all three members (`YV`, `SK`, `VK`) have complete, verified links.**

## Summary Status

| Member | Status | PR & Teammate Review | Jenkins Build | SonarQube Result | Artifactory Artifact |
|---|---|---|---|---|---|
| **Yashwant Vadhan (`YV`)** | Partial — pending PR link (`pending, they add their own PR, Jenkins, SonarQube and Artifactory links`) | _Pending YV PR link_ (direct `main` commits `4f36d03`..`8d8cc72` recorded below) | `fraud-detection-pipeline` `#53` (`SUCCESS`) | `Fraud Detection Gate` `OK` (`89.6%`) | `fraud-detection-maven-local/.../fraud-detection-backend-1.0.0-20261205.134624-6.jar` |
| **Sushil Kumar (`SK`)** | Pending (`pending, they add their own PR, Jenkins, SonarQube and Artifactory links`) | _Pending_ | _Pending_ | _Pending_ | _Pending_ |
| **Vishal Khanna (`VK`)** | Branch & Jenkins verified; awaiting PR open, teammate review/merge & post-merge `main` build | Branch `docs/T7-012-vk-walkthrough` pushed to `vishalkhannac/Real-Time-Fraud-Detection`; PR link & teammate review/merge pending | Branch Build `#18` (`SUCCESS`, `145.5 s`, `http://127.0.0.1:8090/job/fraud-detection-pipeline/18/`); `main` Build `#16` (`SUCCESS`, `213.7 s`) | Branch `#18`: skipped by `CD-008` `main`-only rule; `main` `#16`: `Fraud Detection Gate` `OK` (`coverage: 89.6%`, `new_violations: 0`) | Branch `#18`: skipped by `DR-JEN-02` `main`-only rule; `main` `#16`: `fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261205.153237-2.jar` |

---

## 1. Yashwant Vadhan (`YV`) — Main Pipeline Recorded (PR link pending)

- **Status Note:** Pending — YV to add their own PR link alongside the existing `main` Jenkins, SonarQube, and Artifactory links below.
- **Commits / Changes on `main`:** `4f36d03` (`T1-017`), `01f0c62` (`T4-012`), `c34b262` (`T5-021`), `53eea09` (`T6-019`), `9a8a62d` (`T7-010`), `5d1fa8c` (`T7-007`), `83c2d73` (`T7-008`), `8fe72e7` (`T7-009`), `8d8cc72` (`T7-011`)
- **Jenkins Build:** `fraud-detection-pipeline` `#53` (`SUCCESS`, all 10 stages green)
- **SonarQube Result:** Project `fraud-detection-system` at `http://localhost:9000/dashboard?id=fraud-detection-system` with `Fraud Detection Gate` (`coverage: 89.6%`, Quality Gate `OK`)
- **Artifactory Artifact:** `fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261205.134624-6.jar` (SHA-256 `de747282114de76d1eabda19145a2507565cfc560551e1fff5a988a989b4e4da`)
- **Observations:**
  1. Stages 1–6 verify SHA-256 Git checkout, tooling/DB/Sonar/Artifactory reachability, Maven compilation, Surefire unit tests, Failsafe integration tests, and JaCoCo coverage thresholds (`≥ 90%` fraud/risk, `≥ 70%` overall).
  2. Stages 7–8 run `sonar:sonar` and block publishing via `waitForQualityGate abortPipeline: true` if `Fraud Detection Gate` fails (verified in `#50`).
  3. Stages 9–10 package the Spring Boot JAR + `.sha256` and deploy to `fraud-detection-maven-local` using least-privilege `deployer` credentials.

---

## 2. Sushil Kumar (`SK`) — Pending

- **Status:** pending, they add their own PR, Jenkins, SonarQube and Artifactory links
- **Branch / PR / Review:** _Pending_
- **Jenkins Build:** _Pending_
- **SonarQube Result:** _Pending_
- **Artifactory Artifact:** _Pending_
- **Observations:** _Pending_

---

## 3. Vishal Khanna (`VK`) — Branch & Pipeline Verified (PR Open / Teammate Review Pending)

- **Branch / Commit:** `docs/T7-012-vk-walkthrough` (`339465e`, adding [`docs/evidence/vk-devops-walkthrough-note.md`](vk-devops-walkthrough-note.md)) on `https://github.com/vishalkhannac/Real-Time-Fraud-Detection`
- **PR / Teammate Review:** _Pending PR creation into `vishalkhannac/Real-Time-Fraud-Detection:main` and teammate review/merge_
- **Jenkins Branch Build:** `fraud-detection-pipeline` `#18` (`http://127.0.0.1:8090/job/fraud-detection-pipeline/18/`, **`SUCCESS`**, `145.5 s`)
  - Stages 1–6, 9, and 11 passed: `146` unit tests (`0` failures), `144` PostgreSQL integration tests (`0` failures), all 3 JaCoCo coverage checks met, JAR + `.sha256` packaged, and optional Stage 11 Frontend CI passed (`npm ci`, `lint`, Vite build `646 ms`, Vitest `9` files / `27` tests).
  - Stages 7 (`SonarQube analysis`), 8 (`Quality Gate`), and 10 (`Publish to Artifactory`) were intentionally **skipped** (`when` conditional) because `BRANCH_NAME=docs/T7-012-vk-walkthrough` is not `main` (`CD-008` single-branch SonarQube Community & `DR-JEN-02` `main`-only publishing).
- **SonarQube Result (verified on `main` Build `#16`; post-merge run pending merge):** Project `fraud-detection-system` (`http://localhost:9000/dashboard?id=fraud-detection-system`) — `Fraud Detection Gate` **`OK`** (`coverage: 89.6%`, `new_reliability_rating=1`, `new_security_rating=1`, `new_maintainability_rating=1`, `new_violations=0`).
- **Artifactory Artifact (verified on `main` Build `#16`; post-merge artifact pending merge):** `fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261205.153237-2.jar` (published using least-privilege `deployer` credential).
- **Observations:** Recorded in full across all 11 stages in [`docs/evidence/vk-devops-walkthrough-note.md`](vk-devops-walkthrough-note.md).
