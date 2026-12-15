# Chapters 3–4: Testing Strategy, Results, and DevOps Pipeline

## 1. Testing Strategy

The system follows a multi-layer verification strategy enforced both locally and in CI (`TECH_RULES.md`):

1. **Backend Unit Tests (Maven Surefire `3.5.6`):** Fast, isolated tests covering rule evaluation (`HIGH_VALUE`, `REPEATED_TXN`, `UNUSUAL_SPENDING`, `UNUSUAL_LOCATION`, `HIGH_FREQUENCY`), risk scoring/classification, validation, and service invariants without requiring a running database.
2. **Backend Integration Tests (Maven Failsafe `3.5.6`, `*IT.java`):** Executed single-threaded against real PostgreSQL (`frauddb_test`) with Flyway migrations (`V1`–`V5`), verifying advisory locking, `FOR UPDATE` serialization, `Asia/Kolkata` analytics queries, RBAC boundaries, and append-only audit persistence.
3. **Code Coverage Enforcement (JaCoCo `0.8.16`):** Merged `jacoco.exec` across Surefire and Failsafe (`append=true`), enforcing `>= 70%` overall line coverage and `>= 90%` line coverage on both `com.frauddetection.fraud.*` and `com.frauddetection.risk.*`.
4. **Frontend Automated Verification:** TypeScript compilation (`tsc -b`), ESLint (`eslint .`), Vitest unit/component tests, and Vite production bundling (`vite build`).
5. **API End-to-End & Load Testing:** Postman/Newman collection execution (`43` requests, `83` assertions) and Apache JMeter `5.6.3` load & same-customer concurrency runs (`10`, `25`, and `50` virtual users).

---

## 2. Measured Test and Coverage Results

### 2.1 Backend Tests & JaCoCo Coverage
- **Release Gate Snapshot (`T8-004`, commit `aae6113` — [release-test-evidence.md](../evidence/release-test-evidence.md)):**
  - **Surefire (Unit):** `140` tests, `0` failures, `0` errors, `0` skipped.
  - **Failsafe (Integration):** `142` tests, `0` failures, `0` errors, `0` skipped (`282` total).
  - **JaCoCo Line Coverage (`jacoco-coverage.csv`):**
    | Scope | Covered / Total Lines | Measured Coverage | Required Threshold | Status |
    |---|---:|---:|---:|---|
    | Overall (`backend`) | 3,355 / 3,557 | **94.32%** | `>= 70.00%` | PASS |
    | `com.frauddetection.fraud.*` | 497 / 535 | **92.90%** | `>= 90.00%` | PASS |
    | `com.frauddetection.risk.*` | 276 / 286 | **96.50%** | `>= 90.00%` | PASS |
- **Latest Clean-Clone & CI Runs (`T8-010`, `T8-003`):**
  - Clean-clone backend verification ([clean-clone-setup-verification.md](../evidence/clean-clone-setup-verification.md)): `146 / 146` Surefire unit tests passed in `36.5 s`.
  - Jenkins build `#80` ([devops-evidence-capture.md](../evidence/devops-evidence-capture.md)): `290` total backend tests reported (`146` unit + `144` integration) with SonarQube `coverage = 89.6%` (`new_coverage = 86.6%`).

### 2.2 Frontend & API Collection Verification
- **Frontend (`frontend/`, [clean-clone-setup-verification.md](../evidence/clean-clone-setup-verification.md)):** `npm ci`, `npm run lint`, `npm test` (`9` test files, `27 / 27` tests passed), and `npm run build` (`vite build` in `1.35 s`) all passed with zero errors.
- **Postman / Newman ([postman-run-summary.json](../evidence/postman-run-summary.json), commit `a5c3d08`):** `43` requests, `83` assertions, `0` failed assertions.

### 2.3 JMeter Load & Concurrency Results (`T6-011`)
Executed with Apache JMeter `5.6.3` (`tests/jmeter/fraud-detection-load-plan.jmx`) against Spring Boot `4.1.3` + PostgreSQL `17.12` on a single Windows 11 host (`i7-10750H`, `15.78 GiB` RAM) — [jmeter-load-results.md](../evidence/jmeter-load-results.md):

| Run | Samples | Errors | Error Rate | Avg (ms) | p95 (ms) | Max (ms) | Throughput (req/s) |
|---|---:|---:|---:|---:|---:|---:|---:|
| **10 Users** *(cold JVM)* | 117 | 0 | 0.00% | 183.9 | 514 | 1571 | 16.92 |
| **25 Users** *(warm JVM)* | 237 | 0 | 0.00% | 80.0 | 285 | 323 | 21.17 |
| **50 Users** *(warm JVM)* | 472 | 0 | 0.00% | 82.4 | 289 | 388 | 29.02 |

- **Total Requests:** `826` across all three runs, `0` errors (`0.00%`), zero `503 PROCESSING_BUSY` lock timeouts, zero HikariCP timeouts.
- **Synchronous Screening Latency (warmed):** Unique-customer `POST /api/v1/customer/transactions` averaged `26.4 ms` (`p95 = 35 ms`) at 25 users and `23.6 ms` (`p95 = 32 ms`) at 50 users. Same-customer `FOR UPDATE` serialized requests averaged `44.7 ms` (`p95 = 57 ms`) at 5 threads and `61.7 ms` (`p95 = 99 ms`) at 10 threads.

### 2.4 Limitations of the Tests
1. **Single-Host Contention:** JMeter, the Spring Boot JVM, and Dockerized PostgreSQL ran on the same 6-core laptop; network hops and multi-node contention are not represented, and results do not extrapolate beyond the measured 50-user workload.
2. **Cold-JVM Startup Spike:** The initial 10-user run occurred immediately after backend startup, causing JIT/Hikari/Hibernate warm-up latency (`p95 = 514 ms`, `max = 1571 ms`) that disappeared in warmed 25- and 50-user runs.
3. **Synthetic Test Data:** All unit, integration, Newman, and JMeter runs use synthetic accounts and transactions rather than production payment feeds.
4. **Single-Threaded Integration Suite:** Failsafe `*IT` tests execute against a local `frauddb_test` instance with sequential execution rather than distributed multi-instance deployment tests.

---

## 3. DevOps Lifecycle and CI/CD Pipeline

### 3.1 Git Workflow and Build Standardization
- **Version Control:** GitHub repository (`main` branch) with Conventional Commits tagged by task ID (`[T#]`), pull-request reviews, and `.gitignore` exclusions for `.env`, build outputs, and runtime artifacts.
- **Build Tooling:** Maven Wrapper (`./mvnw` / `mvnw.cmd`) pinned with `maven-enforcer-plugin` (`Java >= 21`) and standardized Surefire/Failsafe/JaCoCo report paths (`backend/target/surefire-reports/`, `backend/target/failsafe-reports/`, `backend/target/site/jacoco/`).

### 3.2 Jenkins Declarative Pipeline (`Jenkinsfile`)
Job `fraud-detection-pipeline` executes 10 mandatory backend stages plus an optional Stage 11 (`Frontend CI (optional)`), containerized via `infra/docker-compose.yml` (`--profile db --profile sonar --profile artifactory --profile jenkins`):

```mermaid
flowchart LR
    S1["1. Checkout"] --> S2["2. Verify tooling"] --> S3["3. Build"] --> S4["4. Unit tests"]
    S4 --> S5["5. Integration tests & coverage"] --> S6["6. Coverage & test reports"]
    S6 --> S7["7. SonarQube analysis"] --> S8["8. Quality Gate"]
    S8 --> S9["9. Package"] --> S10["10. Publish to Artifactory"] --> S11["11. Frontend CI (optional)"]
```

- **Pipeline Reliability (`T7-010`):** Three consecutive green builds (`#32`, `#34`, `#36`) verified in [jenkins-pipeline-reliability.md](../evidence/jenkins-pipeline-reliability.md).
- **Latest Captured Build (`#80`, `2026-12-05T15:46:18Z`):** `SUCCESS` in `235.9 s` across all 11 stages ([devops-evidence-capture.md](../evidence/devops-evidence-capture.md)).

### 3.3 SonarQube Quality Gate & Artifactory Publishing
- **SonarQube (`http://127.0.0.1:9000`, project `fraud-detection-system`):**
  - Gate `Fraud Detection Gate` status: **`OK`** (`caycStatus: over-compliant`).
  - Measured metrics (`#80`): `ncloc = 10286`, `tests = 290`, `coverage = 89.6%` (`new_coverage = 86.6%`), `bugs = 0`, `code_smells = 0`, `security_hotspots = 0`, `duplicated_lines_density = 0.8%`, `new_reliability/security/maintainability_rating = 1 (A)`. Four pre-existing `vulnerabilities` are tracked separately ([sonarqube-findings-resolution.md](../evidence/sonarqube-findings-resolution.md)).
- **JFrog Artifactory (`http://127.0.0.1:8082/artifactory`, repo `fraud-detection-maven-local`):**
  - Latest published snapshot: `com.frauddetection:fraud-detection-backend:1.0.0-SNAPSHOT` (`1.0.0-20261205.154618-12` `.jar` and `.pom`), verified via clean retrieval and SHA-256 checksum matching ([artifactory-artifact-verification.md](../evidence/artifactory-artifact-verification.md)).

### 3.4 Gate Failure Demonstrations
1. **Failing Unit Test Blocks Publishing (`T7-007`):** On temporary branch `demo/t7-007-failing-test`, an intentional unit-test failure aborted the pipeline at Stage 4 (`Unit tests`), skipping Stages 5–10 and preventing any Artifactory upload ([failing-test-blocks-publishing.md](../evidence/failing-test-blocks-publishing.md)).
2. **Failed SonarQube Quality Gate Blocks Publishing (`T7-008`):** Build `#50` under temporary `Strict Demo Gate (T7-008)` aborted at Stage 8 (`waitForQualityGate` `ERROR`), skipping `Package` and `Publish to Artifactory` before restoring `Fraud Detection Gate` ([failed-quality-gate-blocks-publishing.md](../evidence/failed-quality-gate-blocks-publishing.md)).
