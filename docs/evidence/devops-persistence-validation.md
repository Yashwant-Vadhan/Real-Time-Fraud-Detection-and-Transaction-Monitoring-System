# DevOps Persistence & Restart Validation (`T7-013`)

- **Date:** 2026-12-05
- **Verified By:** `YV` (Yashwant Vadhan)
- **Action:** Full `docker compose -f infra/docker-compose.yml --env-file .env --profile db --profile sonar --profile artifactory --profile jenkins down` followed by `up -d --wait` (and `docker restart fraud-jenkins` after updating `/var/jenkins_home/init.groovy.d/02-configure-tools-and-sonar.groovy` to use the 9-arg `SonarInstallation` constructor).

## Persisted State Verified After Restart

1. **PostgreSQL (`fraud-postgres`, `pgdata` volume):**
   - All 4 databases (`artifactory`, `frauddb`, `frauddb_test`, `sonarqube`) survived intact.
2. **Jenkins (`fraud-jenkins`, `jenkins_home` volume):**
   - `fraud-detection-pipeline` job, build history, `JDK 21`, `SonarQube` server (`<credentialsId>sonar-token</credentialsId>`), and all 3 credentials (`sonar-token`, `fraud-test-db`, `artifactory-credentials`) survived intact.
3. **SonarQube (`fraud-sonarqube`, `sonar_data` + `sonar_extensions` + `sonar_logs` volumes):**
   - Project `fraud-detection-system`, custom `Fraud Detection Gate` (`OK`), and `jenkins` webhook survived intact.
4. **Artifactory (`fraud-artifactory`, `artifactory_data` volume):**
   - Repository `fraud-detection-maven-local` and all `17` snapshot items survived intact.
5. **Post-Restart Pipeline Run:**
   - Triggered `fraud-detection-pipeline` build **`#64`** → **`SUCCESS`** (`221.1 s`, all 10 stages green).
