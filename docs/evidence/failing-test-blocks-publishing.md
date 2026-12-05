# Failing Test Blocks Publishing Evidence (`T7-007`)

- **Date:** 2026-12-05
- **Temporary Demo Branch:** `demo/t7-007-failing-test` (commit `a23c61e`, deleted from both local and `origin` after verification; `main` untouched)
- **Temporary Jenkins Job:** `fraud-detection-pipeline-t7-007-demo` `#1` (deleted after verification)
- **Result:** `FAILURE` (`55.5 s`)

## Pipeline Failure Log Excerpt

```text
[INFO] Running com.frauddetection.common.FailingPipelineGateDemoTest
[ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 0.034 s <<< FAILURE! -- in com.frauddetection.common.FailingPipelineGateDemoTest
[ERROR] FailingPipelineGateDemoTest.deliberateFailureForT7007Demo:11 Deliberate test failure for T7-007 to verify failing tests block publishing.
[ERROR] Tests run: 147, Failures: 1, Errors: 0, Skipped: 0
Stage "Integration tests & coverage check" skipped due to earlier failure(s)
Stage "Coverage & test reports" skipped due to earlier failure(s)
Stage "SonarQube analysis" skipped due to earlier failure(s)
Stage "Quality Gate" skipped due to earlier failure(s)
Stage "Package" skipped due to earlier failure(s)
Stage "Publish to Artifactory" skipped due to earlier failure(s)
ERROR: script returned exit code 1
Finished: FAILURE
```

## Artifactory Verification (`fraud-detection-maven-local`)

Queried `GET /artifactory/api/storage/fraud-detection-maven-local/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT` **before** and **after** the failing build:

- **Before:** 4 snapshot builds (`20261205.121925-1` through `20261205.123609-4`)
- **After:** Identical 4 snapshot builds (`20261205.121925-1` through `20261205.123609-4`); **zero new artifacts published**.
