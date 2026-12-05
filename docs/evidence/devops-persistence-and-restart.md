# DevOps Service Persistence & Restart Validation (`T7-013`)

- **Date:** `2026-12-05`
- **Host / Stack:** Local Windows 11 Docker Desktop (WSL2), Compose project `fraud-detection-system` (`infra/docker-compose.yml`, profiles `db`, `sonar`, `artifactory`, `jenkins`)
- **Commit Verified:** `f1171ab` (`ci(jenkins): add optional non-blocking frontend CI stage [T7-014]`)
- **Named Volumes Preserved:** `pgdata`, `sonar_data`, `sonar_extensions`, `sonar_logs`, `artifactory_data`, `jenkins_home`

---

## 1. Pre-Restart State Snapshot

| Service | Container ID (Pre) | Persisted State Verified Before Restart |
|---|---|---|
| **PostgreSQL** (`fraud-postgres`) | `7dc51e403313` | `healthy`; databases `frauddb`, `frauddb_test`, `sonarqube`, `artifactory` |
| **Jenkins** (`fraud-jenkins`) | `b6dcae6e37cf` | `healthy`; job `fraud-detection-pipeline` (`lastSuccess=#14`, 15 builds); credentials `[artifactory-credentials, fraud-test-db, sonar-token]` |
| **SonarQube** (`fraud-sonarqube`) | `1b6311b19c66` | `healthy`; project `fraud-detection-system`; `Fraud Detection Gate` status `OK` (`coverage: 89.6%`); webhook `jenkins -> http://jenkins:8080/sonarqube-webhook/` |
| **Artifactory** (`fraud-artifactory`) | `81d92a3b1ffb` | `healthy`; repo `fraud-detection-maven-local`; deployer auth `HTTP 200`; JAR `/fraud-detection-backend-1.0.0-20261205.151640-1.jar` |

---

## 2. Full Stack Teardown & Restart Procedure

Executed full Compose container removal and clean startup (preserving named volumes — no `-v` flag):

```powershell
docker compose -f infra/docker-compose.yml --env-file .env --profile db --profile sonar --profile artifactory --profile jenkins down
docker compose -f infra/docker-compose.yml --env-file .env --profile db --profile sonar --profile artifactory --profile jenkins up -d --wait
```

All four containers were removed, recreated on a fresh `frauddetection-net` bridge network, and reached `healthy` status.

---

## 3. Post-Restart State Verification (Before Triggering a New Build)

| Service | New Container ID (Post) | Data Survival Check | Result |
|---|---|---|---|
| **PostgreSQL** (`fraud-postgres`) | `d01c86ec69ed` | All 4 databases and isolated roles intact | **PASS** |
| **Jenkins** (`fraud-jenkins`) | `98544beb59e9` | Job `fraud-detection-pipeline` (`lastCompleted=#14`, `lastSuccess=#14`, 15 builds) and all 3 credentials `[artifactory-credentials, fraud-test-db, sonar-token]` intact | **PASS** |
| **SonarQube** (`fraud-sonarqube`) | `9d8e7f082f5d` | Project `fraud-detection-system`, `Fraud Detection Gate` (`OK`, `coverage: 89.6%`), and `jenkins` webhook intact | **PASS** |
| **Artifactory** (`fraud-artifactory`) | `c36075268a03` | Repository `fraud-detection-maven-local`, `deployer` user/permission (`HTTP 200`), and prior JAR `/fraud-detection-backend-1.0.0-20261205.151640-1.jar` intact | **PASS** |

---

## 4. Post-Restart Pipeline Re-Execution

Triggered **`fraud-detection-pipeline` Build `#16`** directly from `main` (`f1171ab`) after the full restart:

- **Build Result:** **`SUCCESS`** (`213.7 s`, all 11 stages including Stage 11 optional Frontend CI).
- **SonarQube Quality Gate:** **`OK`** (`new_reliability_rating=1`, `new_security_rating=1`, `new_maintainability_rating=1`, `coverage=89.6%`, `new_violations=0`).
- **Artifactory Repository Contents After Build `#16`:**
  - `/fraud-detection-backend-1.0.0-20261205.151640-1.jar` *(survived restart)*
  - `/fraud-detection-backend-1.0.0-20261205.153237-2.jar` *(newly published post-restart)*
