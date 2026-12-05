# Artifactory Artifact Retrieval & Execution Verification (`T7-009`)

- **Date:** 2026-12-05
- **Jenkins Build:** `fraud-detection-pipeline` `#53` (`SUCCESS`)
- **Artifactory Repository:** `fraud-detection-maven-local` (`http://127.0.0.1:8082/artifactory`)
- **Artifact:** `com/frauddetection/fraud-detection-backend/1.0.0-SNAPSHOT/fraud-detection-backend-1.0.0-20261205.134624-6.jar`

## Verification Results

1. **Anonymous Download Refused:**
   - Unauthenticated `GET` to the artifact URL returned HTTP `401` (`{"errors":[{"status":401,"message":"Authentication is required"}]}`).
2. **Authenticated Download & SHA-256 Match:**
   - Downloaded with `ARTIFACTORY_USER` (`deployer`) credentials.
   - Downloaded JAR SHA-256: `de747282114de76d1eabda19145a2507565cfc560551e1fff5a988a989b4e4da`
   - Jenkins `#53` archived `.sha256`: `de747282114de76d1eabda19145a2507565cfc560551e1fff5a988a989b4e4da` (`MATCH`)
3. **Runtime Execution & Health Check:**
   - Started the downloaded JAR via `java -jar` (JDK `21.0.8`) with environment-supplied configuration (`.env`, connected to `frauddb` on `fraud-postgres`).
   - `GET /actuator/health` returned HTTP `200`: `{"groups":["liveness","readiness"],"status":"UP"}`.
