# SonarQube Setup Notes (`T0-005`)

- **Image:** `sonarqube:26.11.0.134175-community` (Community Build — single-branch `main` analysis only, per `CD-008`).
- **Database:** `sonarqube` on `fraud-postgres` (`postgres:17.12`), role `sonar`, password from `SONAR_DB_PASSWORD` in `.env`.
- **Port:** `127.0.0.1:9000` only.
- **Persistent volumes:** `sonar_data`, `sonar_extensions`, `sonar_logs`.

## WSL2 Prerequisite
SonarQube's embedded Elasticsearch requires `vm.max_map_count >= 262144`:
```powershell
docker run --rm alpine sysctl vm.max_map_count
# Expected: vm.max_map_count = 262144
```
If lower, configure `kernelCommandLine = "sysctl.vm.max_map_count=262144"` in `%USERPROFILE%\.wslconfig` and run `wsl --shutdown`.

## Startup & Verification
```powershell
docker compose -f infra/docker-compose.yml --env-file .env --profile db --profile sonar up -d --wait
curl.exe -fsS http://127.0.0.1:9000/api/system/status
```
On first boot, change the default `admin` password immediately and generate an analysis token (`SONAR_TOKEN` in local `.env` / `sonar-token` in Jenkins Credentials).
