# Infrastructure Footprint & Minimum Host Requirements (`T0-010`)

## 1. Measurement Environment
- **Host CPU:** AMD Ryzen 7 7840HS w/ Radeon 780M Graphics (8 cores / 16 logical processors)
- **Host RAM:** 15.29 GiB physical RAM (Windows 11 + Docker Desktop WSL2, `7.401 GiB` WSL2 memory limit)
- **Measurement command:** `docker stats --no-stream`

## 2. Measured Container Footprint

| Service | Container | Idle / Steady RAM | Peak Observed RAM | Idle CPU % | Notes |
|---|---|---|---|---|---|
| `postgres` | `fraud-postgres` | `122.2 MiB` | `123.5 MiB` | `4.05%` | Hosts `frauddb`, `frauddb_test`, `sonarqube`, `artifactory` |
| `jenkins` | `fraud-jenkins` | `411.1 MiB` | `526.9 MiB` | `0.37%` | Add ~0.5–1.0 GiB headroom during Maven builds |
| `sonarqube` | `fraud-sonarqube` | `1.536 GiB` | `2.04 GiB` | `1.91%` | Embedded Elasticsearch + web/CE processes |
| `artifactory` | `fraud-artifactory` | `4.163 GiB` | `4.163 GiB` | `12.19%` | Heaviest service (Java + Go router + frontend + metadata) |
| **All 4 combined** | — | **`~6.23 GiB`** | **`~6.85 GiB`** | — | Tight against a `7.401 GiB` WSL2 cap |

## 3. Minimum Host Requirements
- **Minimum for staged/profiled development:** 16 GB host RAM (8 GB WSL2 cap), 4 CPU cores, 20 GB free disk.
- **For running all 4 services + backend + frontend concurrently:** 16–32 GB host RAM with `memory=10GB` (or `8GB` + swap) in `%USERPROFILE%\.wslconfig`.

## 4. Recommended Staged Startup Procedure
1. **Always-on database:**
   ```powershell
   docker compose -f infra/docker-compose.yml --env-file .env --profile db up -d --wait
   ```
2. **Start CI / Quality / Artifact services as needed:**
   ```powershell
   # For SonarQube analysis
   docker compose -f infra/docker-compose.yml --env-file .env --profile db --profile sonar up -d --wait

   # For Jenkins + Artifactory publishing
   docker compose -f infra/docker-compose.yml --env-file .env --profile db --profile jenkins --profile artifactory up -d --wait
   ```
3. **Free RAM when coding locally:** stop `artifactory` or `sonarqube` when not actively running a full CI publish.
