# Failed Quality Gate Blocks Publishing Evidence (`T7-008`)

- **Date:** 2026-12-05
- **Jenkins Build:** `fraud-detection-pipeline` `#50` (`FAILURE`, `201.8 s`)
- **Temporary Demo Gate:** `Strict Demo Gate (T7-008)` (`coverage < 100%`), assigned temporarily to `fraud-detection-system` and deleted after the run (`Fraud Detection Gate` was never edited).
- **SonarQube CE Task:** `5d0ad1b8-9b4c-4577-a814-a21f96d92115` (`status: SUCCESS`, `Quality gate: ERROR`)

## Pipeline Failure Log Excerpt

```text
[Pipeline] { (Quality Gate)
[Pipeline] waitForQualityGate
Checking status of SonarQube task '5d0ad1b8-9b4c-4577-a814-a21f96d92115' on server 'SonarQube'
SonarQube task '5d0ad1b8-9b4c-4577-a814-a21f96d92115' status is 'SUCCESS'
SonarQube task '5d0ad1b8-9b4c-4577-a814-a21f96d92115' completed. Quality gate is 'ERROR'
Stage "Package" skipped due to earlier failure(s)
Stage "Publish to Artifactory" skipped due to earlier failure(s)
ERROR: Pipeline aborted due to quality gate failure: ERROR
Finished: FAILURE
```

## Restoration & Artifactory Verification

- **Restored Gate (`GET /api/qualitygates/get_by_project?project=fraud-detection-system`):** `Fraud Detection Gate` (`default: false`) with all 7 `TECH_RULES §14.3` conditions intact (`new_coverage < 80`, `new_duplicated_lines_density > 3`, `new_security_hotspots_reviewed < 100`, `new_reliability_rating > 1`, `new_security_rating > 1`, `new_maintainability_rating > 1`, `coverage < 70`).
- **Artifactory (`fraud-detection-maven-local`):** `11` items in `/com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT` before and `11` items after (`zero` new artifacts published).
