# SonarQube Local Analysis Evidence (`T6-004`)

- **Project Key:** `fraud-detection-system`
- **Project Name:** `Real-Time Fraud Detection System`
- **Server:** `http://localhost:9000` (SonarQube Community Build `26.11.0.134175`)
- **CE Task ID:** `e4821f8b-1567-4418-b47c-980703084a0d` (`SUCCESS`)
- **Authentication:** `SONAR_TOKEN` supplied via environment variable (not committed)

## Configuration (`backend/pom.xml`)

- `sonar.projectKey`: `fraud-detection-system`
- `sonar.projectName`: `Real-Time Fraud Detection System`
- `sonar.host.url`: `http://localhost:9000`
- `sonar.coverage.jacoco.xmlReportPaths`: `${project.build.directory}/site/jacoco/jacoco.xml`
- `sonar.junit.reportPaths`: `${project.build.directory}/surefire-reports,${project.build.directory}/failsafe-reports`
- `sonar.coverage.exclusions`: `src/main/java/com/frauddetection/FraudDetectionApplication.java,src/main/java/com/frauddetection/**/dto/**,src/main/java/com/frauddetection/**/package-info.java`
- `sonar.scm.disabled` / `sonar.scm.exclusions.disabled`: `true` (per `CD-015`, the repository uses SHA-256 Git object format, which Sonar's embedded JGit cannot parse)

## Dashboard Metrics (`api/measures/component`)

| Metric | Value |
| --- | --- |
| `ncloc` | `10079` |
| `coverage` | `89.6%` |
| `tests` | `281` |
| `test_failures` | `0` |
| `test_errors` | `0` |
| `skipped_tests` | `0` |
| `bugs` | `2` |
| `vulnerabilities` | `4` |
| `code_smells` | `1` |
| `duplicated_lines_density` | `0.8%` |
| `security_hotspots` | `0` |
