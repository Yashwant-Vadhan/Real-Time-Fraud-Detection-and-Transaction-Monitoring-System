# DevOps Exposure & Secret Hardening Checklist (`T7-011`)

- **Date:** 2026-12-05
- **Verified By:** `YV` (Yashwant Vadhan)

## 1. Loopback-Only Port Binding (`127.0.0.1`)

| Service | Container | Docker Port Binding | Host `netstat -ano -p TCP` | Status |
| --- | --- | --- | --- | --- |
| Jenkins | `fraud-jenkins` | `127.0.0.1:8090->8080/tcp` | `127.0.0.1:8090 LISTENING` | PASS |
| SonarQube | `fraud-sonarqube` | `127.0.0.1:9000->9000/tcp` | `127.0.0.1:9000 LISTENING` | PASS |
| Artifactory | `fraud-artifactory` | `127.0.0.1:8082->8082/tcp` | `127.0.0.1:8082 LISTENING` | PASS |
| PostgreSQL | `fraud-postgres` | `5432/tcp` (bridge-only; `127.0.0.1:5432:5432` in Compose) | Not exposed on `0.0.0.0` | PASS |

## 2. Anonymous Access & Docker Socket Checks

- **Jenkins Anonymous Access:** Unauthenticated `GET http://127.0.0.1:8090/api/json` and `GET http://127.0.0.1:8090/job/fraud-detection-pipeline/api/json` both rejected with `Authentication required` (redirect to `/login`).
- **Docker Socket Mounts:** Inspected `.Mounts` on `fraud-postgres`, `fraud-sonarqube`, `fraud-jenkins`, and `fraud-artifactory` — **zero** containers mount `/var/run/docker.sock`.

## 3. Console Logs, Artifacts & Repository Secret Scan

- **Jenkins Build `#53` Console Log:** Scanned all `456,309` characters against all 11 `.env` secret values (`POSTGRES_PASSWORD`, `FRAUD_DB_PASSWORD`, `FRAUD_TEST_DB_PASSWORD`, `SONAR_DB_PASSWORD`, `ARTIFACTORY_DB_PASSWORD`, `ARTIFACTORY_MASTER_KEY`, `JENKINS_ADMIN_PASSWORD`, `SONAR_TOKEN`, `SONAR_ADMIN_PASSWORD`, `ARTIFACTORY_PASSWORD`, `APP_JWT_SECRET`) → **`0` secrets leaked**.
- **Jenkins Build `#53` Archived Artifacts:** Inspected all `657` archived artifact paths → **`0` credential/env/key files** (only `.jar`, `.sha256`, JaCoCo reports, and Surefire/Failsafe XMLs).
- **Tracked Git Files:** `git grep` confirmed zero real secrets committed; every secret entry in `.env.example` equals `CHANGE_ME`.
