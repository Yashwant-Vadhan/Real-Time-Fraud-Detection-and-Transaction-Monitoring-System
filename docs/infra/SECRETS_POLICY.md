# Environment and Secrets Policy

This document implements the secret-management rules in [TECH_RULES.md §8 & §13](../planning/TECH_RULES.md).

## 1. Local Environment (`.env` vs `.env.example`)
- **`.env.example`** (committed): lists every variable in `TECH_RULES.md §13.3` with a `CHANGE_ME` placeholder and **no real values**.
- **`.env`** (git-ignored): each developer copies `.env.example` to `.env` and replaces `CHANGE_ME` with strong random values.

### Generating Strong Random Secrets
- **Git Bash / WSL2 / Linux / macOS:**
  ```bash
  openssl rand -base64 48
  ```
- **Windows PowerShell (or Python 3):**
  ```powershell
  python -c "import secrets; print(secrets.token_hex(32))"
  ```
- `APP_JWT_SECRET` must be at least 32 bytes (256 bits) and has no default value.

## 2. Jenkins Credentials Inventory
CI/CD secrets are **never** stored in `Jenkinsfile`, `pom.xml`, or committed `.env` files. They are created in **Manage Jenkins → Credentials → System → Global credentials** by the DevOps/Jenkins administrator (`YW` / `YV`):

| Credential ID | Jenkins Type | Purpose | Owner / Creator |
|---|---|---|---|
| `sonar-token` | Secret text | SonarQube project analysis token for `./mvnw sonar:sonar` | DevOps admin (`YW`/`YV`) generated in SonarQube UI (`T0-005`) |
| `artifactory-credentials` | Username with password | Least-privilege `deployer` user for `fraud-detection-maven-local` (`T0-006`) | DevOps admin (`YW`/`YV`) created in Artifactory UI (`T0-006`) |
| `fraud-test-db` | Username with password | Integration test PostgreSQL role (`fraud_test` on `frauddb_test`) | DevOps admin (`YW`/`YV`) matching `FRAUD_TEST_DB_PASSWORD` in `.env` (`T0-004`) |

## 3. Pre-Commit / Pre-Push Manual Secret-Scan Checklist
Before committing or merging any PR, run a grep-based scan across all tracked files to confirm no real secrets, private keys, or non-placeholder credentials are present:

```powershell
git grep -n -E "(BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY|ghp_[A-Za-z0-9]{20,}|AKIA[0-9A-Z]{16}|sqp_[A-Za-z0-9]{20,})"
git grep -n -E "^(POSTGRES_PASSWORD|FRAUD_DB_PASSWORD|FRAUD_TEST_DB_PASSWORD|SONAR_DB_PASSWORD|APP_JWT_SECRET|SONAR_TOKEN|ARTIFACTORY_PASSWORD)=" -- ":!.env"
```

Expected result: **zero** private keys/tokens, and every secret assignment in `.env.example` equals `CHANGE_ME`.
