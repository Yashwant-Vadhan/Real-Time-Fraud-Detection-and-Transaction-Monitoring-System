# Jenkins Pipeline Reliability Evidence (`T7-010`)

- **Job:** `fraud-detection-pipeline` (`main` branch)
- **Date:** 2026-12-05
- **Commit Tested:** `0f4977cdd39cb02c01311f314ea544a596c8c9ada75b98d9dc17a7b7403b56b5`

## Consecutive Green Builds on `main`

| Build # | Result | Duration | Notes |
| --- | --- | --- | --- |
| `#32` | `SUCCESS` | 228.9 s | All 10 stages green (Unit + IT + JaCoCo 94.35% line + SonarQube + Quality Gate + Package + Artifactory deploy) |
| `#34` | `SUCCESS` | 210.2 s | All 10 stages green |
| `#36` | `SUCCESS` | 209.1 s | All 10 stages green |

*(Scheduled `H/5 * * * *` timer-poll builds `#33`, `#35`, and `#37` exited `NOT_BUILT` because `origin/main` SHA was unchanged.)*

## Reliability Controls (`Jenkinsfile`)

- **Global & Gate Timeouts:** `timeout(time: 45, unit: 'MINUTES')` on the pipeline and `timeout(time: 10, unit: 'MINUTES')` around `waitForQualityGate abortPipeline: true, credentialsId: 'sonar-token'`.
- **No Concurrent Builds:** `disableConcurrentBuilds()` in both `Jenkinsfile` and the job definition prevents workspace/DB/port races.
- **Workspace & Log Hygiene:** `buildDiscarder(logRotator(numToKeepStr: '20'))`, `git reset --hard origin/main` in Stage 1 (`Checkout`), and `./mvnw -B -ntp clean compile` in Stage 3 (`Build`).
- **No Retry Wrapper:** `Jenkinsfile` contains zero `retry(...)` blocks; any test, coverage, or gate failure immediately fails the build.

## Flaky Test Policy

1. **Fix, never retry-to-green:** Adding `retry(...)`, `@RepeatedTest` workarounds, or ignoring failing tests in `Jenkinsfile` or Maven Surefire/Failsafe is prohibited.
2. **Root-cause remediation:** Any intermittent failure (timing, clock skew, executor shutdown, or DB lock contention) must be reproduced and fixed deterministically (e.g., injected `Clock`, explicit `await`, or isolated test state) before merging to `main`.
3. **Stop-the-line:** A red build on `main` blocks packaging and Artifactory publishing (`DR-JEN-02`) until fixed.
