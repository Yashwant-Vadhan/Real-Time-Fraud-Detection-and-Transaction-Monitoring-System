# Jenkins Tools, Credentials, and SonarQube Integration (`T7-001`)

This document records the Jenkins CI configuration for the Fraud Detection System (`TECH_RULES.md` §14–15, `SECRETS_POLICY.md` §2). **No secrets are stored in this file or in Git.**

## 1. Global Tools
- **JDK:** `JDK 21` pointing to `/opt/java/openjdk` (Temurin `21.0.13.1+2-LTS` inside the `fraud-jenkins` container).
- **Maven:** Executed via `./mvnw -B -ntp` from the repository's `backend/` directory (no global Maven installation required).
- **Auto-configuration:** [02-configure-tools-and-sonar.groovy](../../infra/jenkins/init.groovy.d/02-configure-tools-and-sonar.groovy) registers `JDK 21` and the `SonarQube` server installation on startup.

## 2. Jenkins Credentials (`Manage Jenkins → Credentials → System → Global`)
All CI/CD secrets are stored exclusively in Jenkins Credentials (`credentials.xml` inside the `jenkins_home` volume) and masked in build logs:

| Credential ID | Type | Purpose |
|---|---|---|
| `sonar-token` | Secret text | SonarQube `GLOBAL_ANALYSIS_TOKEN` used by `withSonarQubeEnv('SonarQube')` and `./mvnw sonar:sonar` |
| `artifactory-credentials` | Username with password | Least-privilege `deployer` account for `fraud-detection-maven-local` |
| `fraud-test-db` | Username with password | PostgreSQL `fraud_test` role for `frauddb_test` integration tests |

## 3. SonarQube Server & Webhook
- **Jenkins SonarQube Server Name:** `SonarQube`
- **Server URL (internal Docker network):** `http://sonarqube:9000`
- **Server Authentication Token Credential ID:** `sonar-token`
- **SonarQube Webhook:** `jenkins` → `http://jenkins:8080/sonarqube-webhook/`
  - Note: Because Jenkins and SonarQube communicate over the internal `frauddetection-net` Docker bridge network, `sonar.validateWebhooks` is set to `false` in SonarQube Administration so local bridge webhook delivery is permitted.

## 4. Pipeline Job & SCM Polling (`T7-006`)
- **Job name:** `fraud-detection-pipeline`
- **Branch:** `main` (per `CD-014` and `CD-008` single-branch SonarQube Community Build).
- **Polling & Manual Trigger (`D-14`):** Configured with `H/5 * * * *` (`TimerTrigger`) plus manual **Build Now** trigger.
- **SHA-256 Repository Bootstrap (`CD-015`):** Because the GitHub repository uses SHA-256 object format (64-character commit hashes) and Jenkins's `git-client` JGit `ObjectId.fromString` only accepts 40-character SHA-1 hashes, the job uses CLI `git` (`GIT_DEFAULT_HASH=sha256`):
  - On scheduled `H/5 * * * *` polls, it checks `git ls-remote ... refs/heads/main` against `.last_polled_sha` and runs `Jenkinsfile` only when a new commit is detected.
  - On manual triggers, it always pulls `origin/main` and evaluates [`Jenkinsfile`](../../Jenkinsfile).
- **Verification:**
  - Confirmed `H/5 * * * *` trigger is present in `fraud-detection-pipeline` `config.xml`.
  - Executed `fraud-detection-pipeline` build `#7` (`Commit e665e7884de6`) → **`SUCCESS`**.
  - Earlier `T7-001` temporary verification pipeline (`t7-001-verify`, deleted afterward) confirmed `withSonarQubeEnv('SonarQube')` reached `http://sonarqube:9000/api/system/status` (`UP`) and all credentials were masked (`****`).
