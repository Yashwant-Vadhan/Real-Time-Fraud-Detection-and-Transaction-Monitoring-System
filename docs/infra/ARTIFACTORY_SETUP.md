# JFrog Artifactory OSS Setup Notes (`T0-006`)

- **Image:** `releases-docker.jfrog.io/jfrog/artifactory-oss@sha256:37206853fd53d65afe3b1761ae1d1b23bb90e4ac93bd817d95f6b40eded3f173` (Artifactory OSS `7.161.26`).
- **Database:** Artifactory OSS 7.x dropped embedded Derby and requires PostgreSQL (`JF_SHARED_DATABASE_TYPE=postgresql`). It uses the dedicated `artifactory` database and `artifactory` role on `fraud-postgres` (`ARTIFACTORY_DB_PASSWORD` in `.env`).
- **Master key:** `ARTIFACTORY_MASTER_KEY` (64 hex chars) passed via `JF_SHARED_SECURITY_MASTERKEY`.
- **Port:** `127.0.0.1:8082` only (`http://artifactory:8082/artifactory` inside `frauddetection-net`).
- **Persistent volume:** `artifactory_data` (`/var/opt/jfrog/artifactory`).

## Repository & Least-Privilege User
1. **Local Maven repository:** `fraud-detection-maven-local` (`maven-2-default` layout, Releases + Snapshots enabled).
2. **Deployer user:** `deployer` (non-admin).
3. **Permission target:** `fraud-detection-maven-local-deploy` granting `deployer` Read + Deploy/Cache on `fraud-detection-maven-local` only (no Manage/Admin, no anonymous download).
4. **Credentials:** stored only in local git-ignored `.env` (`ARTIFACTORY_USER`, `ARTIFACTORY_PASSWORD`) and Jenkins Credentials (`artifactory-credentials`).
