# Clean-Clone Setup Verification (`T8-010`)

- **Date:** 2026-12-15
- **Verified By:** `YV` (Yashwant Vadhan)
- **Repository:** `https://github.com/Yashwant-Vadhan/Real-Time-Fraud-Detection-and-Transaction-Monitoring-System.git` (`main`)

## Clean-Clone Steps Executed

1. **Clone:** Cloned `main` into a fresh temporary directory (`clean-clone-t8-010` / `clean-clone-t8-010-fe`) and copied `.env` (matching `.env.example` keys with populated values).
2. **Backend Build & Unit Tests:** Ran `.\mvnw.cmd -B -ntp clean test package` with JDK `21.0.8` → `146/146` unit tests passed, JAR packaged (`BUILD SUCCESS`, `36.5 s`).
3. **Frontend Install, Lint, Test & Build:** Ran `npm ci`, `npm run lint`, `npm test` (`9` test files, `27/27` tests passed), and `npm run build` (`tsc -b && vite build`, `1.35 s`).
4. **Runtime & DevOps Stack:** Verified separately via `T7-009` (`java -jar` with `.env` + `/actuator/health` `UP`) and `T7-013` / `T8-003` (`fraud-postgres`, `fraud-sonarqube`, `fraud-artifactory`, `fraud-jenkins` healthy, Jenkins `#80` green).

## Corrections Handed to `T8-005` (`README.md`)

1. **Docker Compose path and `--env-file`:** `README.md` listed `docker compose --profile db up -d`; because the Compose file is at `infra/docker-compose.yml` and `.env` is at the repository root, the exact command is:
   `docker compose -f infra/docker-compose.yml --env-file .env --profile db up -d --wait`
2. **Windows port `5432` conflict:** If a local Windows PostgreSQL service (e.g., `postgresql-x64-17`) is listening on `5432`, stop it before starting `fraud-postgres` so integration tests (`./mvnw -B verify`) and the backend connect to `fraud-postgres` on `127.0.0.1:5432`.
3. **Environment variables & JDK 21:** `JAVA_HOME` must point to JDK 21+ (use `.\mvnw.cmd` in Windows PowerShell). Running `./mvnw -B clean verify` requires `FRAUD_TEST_DB_PASSWORD` from `.env`, and running the backend requires loading `.env` (`SPRING_DATASOURCE_*`, `APP_JWT_SECRET`, `APP_BOOTSTRAP_ADMIN_*`).
4. **`next_task.py` path and flags:** `next_task.py` lives at the **repository root** (not `docs/planning/next_task.py`), and `todo.md` is at `docs/planning/todo.md`, so invocations use `--todo docs/planning/todo.md` (and `--prd docs/planning/PRD.md` for `requirements`/`validate`).
5. **Database migrations:** `database/migrations/` contains `V1..V6` (not `V1..V5`).
