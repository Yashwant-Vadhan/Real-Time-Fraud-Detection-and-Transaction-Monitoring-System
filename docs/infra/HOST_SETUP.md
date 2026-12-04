# Windows Host Setup & Troubleshooting Guide (`T0-009`)

This guide prepares a Windows 11 developer machine with **Docker Desktop (WSL2)**, **Temurin JDK 21 LTS**, **Node.js Active LTS**, and **Git** to run the Fraud Detection system and its CI/CD infrastructure.

## 1. Prerequisites
1. **Git:** Install Git for Windows (`git --version`).
2. **Temurin JDK 21 LTS:** Install Eclipse Temurin JDK 21 (`21.0.x-LTS`) and verify `java -version` prints `21.x`.
   - Note: `./mvnw` is used for all Maven builds; no global Maven install is required.
3. **Node.js Active LTS:** Install Node.js LTS (`24.x`, `node -v` / `npm -v`).
4. **Docker Desktop (WSL2 backend):** Enable **Use the WSL 2 based engine** in Docker Desktop Settings.

## 2. WSL2 Configuration (`.wslconfig`)
Create or edit `%USERPROFILE%\.wslconfig`:
```ini
[wsl2]
memory=8GB
processors=4
kernelCommandLine=sysctl.vm.max_map_count=262144
```
Apply changes by restarting WSL2:
```powershell
wsl --shutdown
```
Verify `vm.max_map_count` inside Docker:
```powershell
docker run --rm alpine sysctl vm.max_map_count
# Expected: vm.max_map_count = 262144
```

## 3. Environment File (`.env`)
Copy `.env.example` to `.env` in the repository root and replace every `CHANGE_ME` with strong random values (see [SECRETS_POLICY.md](SECRETS_POLICY.md)). Never commit `.env`.

## 4. Staged Startup with Compose Profiles
Because all four containers together consume `~6.23 GiB` RAM ([INFRASTRUCTURE_FOOTPRINT.md](INFRASTRUCTURE_FOOTPRINT.md)), start only the profiles you need:

```powershell
# 1. Database only (day-to-day backend/frontend development)
docker compose -f infra/docker-compose.yml --env-file .env --profile db up -d --wait

# 2. Add SonarQube when running static analysis
docker compose -f infra/docker-compose.yml --env-file .env --profile db --profile sonar up -d --wait

# 3. Add Jenkins & Artifactory for CI/publishing
docker compose -f infra/docker-compose.yml --env-file .env --profile db --profile jenkins --profile artifactory up -d --wait
```

Verify running services are healthy and bound to `127.0.0.1` only:
```powershell
docker compose -f infra/docker-compose.yml --env-file .env ps
```

## 5. Troubleshooting (Actual Issues Hit & Resolved)

### Issue 1: Port `5432` bind permission error when starting `fraud-postgres`
- **Symptom:**
  `listen tcp4 127.0.0.1:5432: bind: An attempt was made to access a socket in a way forbidden by its access permissions.`
- **Cause:** A local Windows PostgreSQL service (`postgresql-x64-17`) is already listening on `0.0.0.0:5432`.
- **Fix:**
  1. Press `Win + R` → `services.msc`.
  2. Locate **`postgresql-x64-17 - PostgreSQL Server 17`**, right-click → **Stop** (and optionally set Startup type to **Manual**).
  3. Re-run `docker compose -f infra/docker-compose.yml --env-file .env --profile db up -d --wait`.

### Issue 2: SonarQube exits on startup (`max virtual memory areas vm.max_map_count [65530] is too low`)
- **Fix:** Ensure `kernelCommandLine=sysctl.vm.max_map_count=262144` is in `%USERPROFILE%\.wslconfig` and run `wsl --shutdown`, then restart Docker Desktop.

### Issue 3: Artifactory OSS fails with `master.key` / `DB Type derby is not allowed`
- **Cause:** Artifactory OSS 7.x dropped embedded Derby and requires both `JF_SHARED_SECURITY_MASTERKEY` and a PostgreSQL database.
- **Fix:** Ensure `ARTIFACTORY_MASTER_KEY` (64 hex chars) and `ARTIFACTORY_DB_PASSWORD` are set in `.env`, and start `--profile db` so `fraud-postgres` creates the `artifactory` database and role.

### Issue 4: Artifactory slow startup / `linux/arm64` platform mismatch warning
- **Fix:** Ensure `infra/docker-compose.yml` uses the `linux/amd64` image digest (`sha256:37206853...`) rather than the `arm64` child manifest.
