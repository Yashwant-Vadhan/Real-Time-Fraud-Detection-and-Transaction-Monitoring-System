# Vishal Khanna (`VK`) — DevOps Lifecycle Walkthrough Notes (`T7-012`)

- **Member:** Vishal Khanna (`VK`)
- **Branch:** `docs/T7-012-vk-walkthrough` (fork: `https://github.com/vishalkhannac/Real-Time-Fraud-Detection`)
- **Date:** `2026-12-05`

## Pipeline Stage Observations (`Jenkinsfile`)

1. **Stage 1 (`Checkout`):** Uses CLI Git with `GIT_DEFAULT_HASH=sha256` (`CD-015`) to check out the target repository and branch cleanly without relying on JGit's SHA-1-only object parser.
2. **Stage 2 (`Verify tooling`):** Confirms Temurin JDK 21, Maven Wrapper (`./mvnw`), and live reachability of PostgreSQL (`postgres:5432`), SonarQube (`sonarqube:9000/api/system/status` = `UP`), and Artifactory (`artifactory:8082/artifactory/api/system/ping` = `OK`) inside `frauddetection-net`.
3. **Stage 3 (`Build`):** Runs `./mvnw -B -ntp clean compile` from `backend/`.
4. **Stage 4 (`Unit tests`):** Runs Maven Surefire (`*Test`, 146 unit tests) without Spring or DB startup.
5. **Stage 5 (`Integration tests & coverage check`):** Runs Maven Failsafe (`*IT`, 144 real PostgreSQL integration tests against `frauddb_test` using masked Jenkins credential `fraud-test-db`) and enforces JaCoCo thresholds (`>= 70%` overall, `>= 90%` `fraud..` and `risk..`).
6. **Stage 6 (`Coverage & test reports`):** Confirms `jacoco.xml`, Surefire XML, and Failsafe XML exist; `post { always }` publishes JUnit/JaCoCo reports and archives build artifacts.
7. **Stage 7 (`SonarQube analysis` — `main` only per `CD-008`):** Executes `./mvnw sonar:sonar` inside `withSonarQubeEnv('SonarQube')` with masked `sonar-token`; skipped on feature branches because SonarQube Community Build supports single-branch `main` analysis only.
8. **Stage 8 (`Quality Gate` — `main` only per `CD-008`):** Waits on `Fraud Detection Gate` via `waitForQualityGate abortPipeline: true` (10-minute timeout); a failing gate aborts the pipeline before packaging/publishing.
9. **Stage 9 (`Package`):** Packages the Spring Boot executable JAR and generates its `.sha256` checksum.
10. **Stage 10 (`Publish to Artifactory` — `main` only per `DR-JEN-02`):** Deploys the JAR to `fraud-detection-maven-local` via `infra/jenkins/maven-settings.xml` using least-privilege `deployer` (`artifactory-credentials`); skipped on feature branches so unmerged PRs never publish.
11. **Stage 11 (`Frontend CI (optional)` — `D-21` / `T7-014`):** Runs `npm ci`, `npm run lint`, `npm run build`, and `npm test` (Vitest + RTL) inside `catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE')` after Stage 10 so frontend issues report visibility without blocking backend publishing.
