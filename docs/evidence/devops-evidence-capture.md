# DevOps Evidence Capture (`T8-003`)

- **Captured Date:** 2026-12-15 (evidencing 2026-12-05 pipeline, SonarQube, and Artifactory runs)
- **Captured By:** `YV` (Yashwant Vadhan)
- **Secret Check:** All excerpts below contain zero tokens, passwords, or credentials.

## 1. Jenkins Stage View & Console Excerpts (`fraud-detection-pipeline` `#80`)

- **Job:** `fraud-detection-pipeline`
- **Build:** `#80` — **`SUCCESS`** (`235.9 s`, `2026-12-05T15:46:18Z`)
- **Stages Executed (all 10 mandatory stages + optional Stage 11):**

```text
[Pipeline] { (Checkout)
[Pipeline] { (Verify tooling)
[Pipeline] { (Build)
[Pipeline] { (Unit tests)
[Pipeline] { (Integration tests & coverage check)
[Pipeline] { (Coverage & test reports)
[Pipeline] { (SonarQube analysis)
[Pipeline] { (Quality Gate)
[Pipeline] { (Package)
[Pipeline] { (Publish to Artifactory)
[Pipeline] { (Frontend CI (optional))
[Pipeline] { (Declarative: Post Actions)
Finished: SUCCESS
```

## 2. SonarQube Dashboard & Quality Gate (`fraud-detection-system`)

- **Server:** `http://127.0.0.1:9000` (SonarQube Community Build `26.11.0.134175`)
- **Quality Gate:** `Fraud Detection Gate` → **`OK`** (`caycStatus: over-compliant`)
  - `new_coverage`: `86.6%` (threshold `≥ 80%`)
  - `coverage` (overall): `89.6%` (threshold `≥ 70%`)
  - `new_duplicated_lines_density`: `0.0%` (threshold `≤ 3%`)
  - `new_reliability_rating`: `1` / A
  - `new_security_rating`: `1` / A
  - `new_maintainability_rating`: `1` / A
- **Dashboard Measures (`api/measures/component`):**
  - `ncloc`: `10286`
  - `tests`: `290`
  - `coverage`: `89.6%`
  - `bugs`: `0`
  - `code_smells`: `0`
  - `security_hotspots`: `0`
  - `duplicated_lines_density`: `0.8%`
  - `vulnerabilities`: `4` (pre-existing findings tracked separately)
- **Additional SonarQube Evidence:** [sonarqube-local-analysis.md](sonarqube-local-analysis.md), [sonarqube-quality-gate.md](sonarqube-quality-gate.md)

## 3. Artifactory Published Artifact Listing (`fraud-detection-maven-local`)

- **Repository:** `fraud-detection-maven-local` (`http://127.0.0.1:8082/artifactory`)
- **Latest Snapshot (`maven-metadata.xml`):**
  - `groupId`: `com.frauddetection`
  - `artifactId`: `fraud-detection-backend`
  - `version`: `1.0.0-SNAPSHOT`
  - `snapshot`: `timestamp=20261205.154618`, `buildNumber=12`
  - `value`: `1.0.0-20261205.154618-12` (`.jar` and `.pom`)
- **Retrieval & SHA-256 Verification:** [artifactory-artifact-verification.md](artifactory-artifact-verification.md)

## 4. Failure Demonstrations

1. **Failing Unit Test Blocks Publishing (`T7-007`):** [failing-test-blocks-publishing.md](failing-test-blocks-publishing.md) — temporary branch `demo/t7-007-failing-test` failed at Stage 4 (`Unit tests`), skipping Stages 5–10 with zero artifacts published.
2. **Failed Quality Gate Blocks Publishing (`T7-008`):** [failed-quality-gate-blocks-publishing.md](failed-quality-gate-blocks-publishing.md) — Jenkins `#50` aborted at Stage 8 (`waitForQualityGate` `ERROR`) under temporary `Strict Demo Gate (T7-008)`, skipping `Package` and `Publish to Artifactory`, then restored `Fraud Detection Gate`.
