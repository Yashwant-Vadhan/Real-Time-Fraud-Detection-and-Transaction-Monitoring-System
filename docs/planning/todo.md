# todo.md — Implementation Roadmap for Antigravity

| | |
|---|---|
| **Version** | 1.0 (planning baseline) · 2026-12-04 |
| **Depends on** | [PRD.md](PRD.md) · [DESIGN.md](DESIGN.md) · [TECH_RULES.md](TECH_RULES.md) |
| **Machine-readable** | Every task below is a fenced `task` block; member availability is the `availability` block. [next_task.py](next_task.py) reads and (only on explicit commands) edits **these blocks**, so there is no second copy of task data anywhere. |
| **Status** | Nothing implemented yet. All tasks are `NOT_STARTED`. |

> **Antigravity:** do not read this whole file. Run `python docs/planning/next_task.py next --member <CODE>`, implement that one task, then follow TECH_RULES §17.

---

## 1. How this roadmap works

**Task fields** (all required, same names in the blocks and in the utility): `id` · `title` · `owner` (primary) · `support` (cross-member reviewers/collaborators, at least one) · `priority` · `status` · `depends` · `requires` (PRD requirement IDs the task helps satisfy) · `est` (relative effort in minutes, used only for workload balance) · `description` · `acceptance` (criteria) · `deliverables`. Optional, written by the tool: `evidence`, `completed`, `note`.

**Status system:** `NOT_STARTED` → `IN_PROGRESS` → `COMPLETED`; `BLOCKED` is an explicit side state (needs a `note`). A `NOT_STARTED` task that is waiting for dependencies is *derived* as waiting by the tool; it is not stored as `BLOCKED`.

**Priority:** **P0 = mandatory academic requirement** (release-blocking) · **P1 = important** (after the P0 application is stable) · **P2 = optional enhancement** (never delays P0/P1). A P0 task never depends on a P1/P2 task. Within each phase below, mandatory (P0) tasks come first, then enhancements.

**Member availability** is stored in the block below as `CODE: AVAILABLE|UNAVAILABLE | Full name` and changed only with `next_task.py availability <CODE> <STATE>`. The tool never recommends a task whose owner is `UNAVAILABLE`; `reassign` lets another member take it over.

```availability
YV: AVAILABLE | Yashwant Vadhan
SK: AVAILABLE | Sushil Kumar
YW: AVAILABLE | Yaashwanth
VK: AVAILABLE | Vishal Khanna
```

**Selection rule (deterministic):** eligible = `NOT_STARTED` + all dependencies `COMPLETED` + owner `AVAILABLE` + owner has nothing `IN_PROGRESS`. Order: P0 → P1 → P2, then more downstream tasks first, then task ID. Completion needs `--evidence` **and** `--confirm`; nothing is completed automatically.

**Phase gates** are tasks named "Phase N gate". A gate is completed only with run evidence, and later phases depend on it. **Intentional parallel tracks** (CD-012): frontend foundation (T5-001…T5-006), the Jenkins/pipeline build-out (T7-001…T7-004) and Phase 6 backend-quality tasks start after the gates named in their `depends`, not after every earlier phase, so all four members can work at once.

### Utility quick reference (run from the repository root)
```
python docs/planning/next_task.py next --member YV        # one recommended task (or why none)
python docs/planning/next_task.py show T3-004             # full task details
python docs/planning/next_task.py start T3-004            # claim it (IN_PROGRESS)
python docs/planning/next_task.py done T3-004 --evidence "mvn verify green, commit abc123" --confirm
python docs/planning/next_task.py block T3-004 --reason "waiting for decision CD-014"
python docs/planning/next_task.py availability SK UNAVAILABLE
python docs/planning/next_task.py reassign T3-004 --to YV --reason "SK on leave"
python docs/planning/next_task.py list --status IN_PROGRESS
python docs/planning/next_task.py requirements --unsatisfied
python docs/planning/next_task.py workload
python docs/planning/next_task.py validate                # structure + PRD coverage
python docs/planning/next_task.py selftest                # built-in tests
```

---

## 2. Team allocation

Effort is balanced by complexity and responsibility, not task count (run `workload` for the current numbers). **Every task has a primary owner and at least one supporting member who reviews the pull request.**

| Member | Code | Role | Primary ownership |
|---|---|---|---|
| Yashwant Vadhan | **YV** | Technical lead & core system engineering | Architecture coordination; security framework, login, customer module; **transaction processing pipeline and transaction management**; simulation (generator, auto-run, fraud scenarios); alert/notification integration into the pipeline; customer-management APIs and pages; integration, boundary reviews, phase gates, final integration, project report core |
| Sushil Kumar | **SK** | Core backend & fraud detection engineering | **Fraud rule engine, weighted risk scoring, rule configuration**; database schema and migrations; registration, admin bootstrap, audit module; alerts, **investigation workflow**, fraud cases, notifications; detection-rule validation; admin Alert-investigation and Detection-Rules pages; security review |
| Yaashwanth | **YW** | DevOps & CI/CD engineering | Docker Compose infrastructure; Maven build; **Jenkins pipeline**; **SonarQube analysis and Quality Gate**; **JFrog Artifactory publishing**; environment/secrets configuration; pipeline reliability and security hardening; database-performance checks; analytics backend, charts and admin overview pages; optional deployment |
| Vishal Khanna | **VK** | Quality engineering & application delivery | **JUnit 5 / Mockito / integration-test strategy and infrastructure**; independent boundary, concurrency, authorization and investigation test suites; **Postman**; **JMeter**; React frontend foundation and customer experience; frontend–backend integration; end-to-end validation; test reporting; README and evidence |

**Cross-member rules.** YV and SK jointly own the core engine and major logic (each reviews the other's core work). YW and VK own substantial engineering in their areas, not documentation-only work. **Every member contributes to the DevOps lifecycle**: Git/GitHub (T0-011, VK), secrets policy (T0-008, SK), host setup on every machine (T0-009), the end-to-end pipeline walkthrough where each of YV, SK and VK performs a change through branch → PR → Jenkins → Sonar → Artifactory (T7-012), and the pipeline-failure demonstrations (T7-007, T7-008).

**Dependencies between members (main hand-offs):** SK's migrations → YV's entities and VK's migration tests · YV's pipeline (T2-004) + SK's engine → YV's wiring (T3-012) → VK's boundary/concurrency suites · SK's alert/investigation APIs → VK's customer alert pages, YW's admin alert list, SK's investigation page · YW's Maven/Jenkins/Sonar setup ⇄ everyone's tests and coverage · VK's API contract client ⇄ YV/SK endpoints.

---

## 3. Phase overview

| Phase | Name | Tasks | Exit |
|---|---|---|---|
| 0 | Repository and development environment foundation | T0-001 … T0-013 | T0-013 |
| 1 | Backend foundation, database, authentication | T1-001 … T1-020 | T1-020 |
| 2 | Transaction management and simulation | T2-001 … T2-013 | T2-013 |
| 3 | Fraud detection engine and weighted risk scoring | T3-001 … T3-023 | T3-023 |
| 4 | Alerts, fraud investigation, audit logging, analytics | T4-001 … T4-020 | T4-020 |
| 5 | React frontend and dashboards | T5-001 … T5-027 | T5-027 |
| 6 | Testing, validation and SonarQube | T6-001 … T6-020 | T6-020 |
| 7 | Jenkins CI/CD and Artifactory integration | T7-001 … T7-015 | T7-015 |
| 8 | Documentation, screenshots and final verification | T8-001 … T8-015 | T8-015 |
| 9 | Optional deployment (P2) | T9-001 … T9-008 | T9-008 |

---

## Phase 0 — Repository and development environment foundation

### Mandatory (P0)

```task
id: T0-001
title: Create repository skeleton and ignore rules
owner: YV
support: VK, YW
priority: P0
status: COMPLETED
evidence: Created repo skeleton (.gitkeep in 8 dirs), .gitignore, .editorconfig, and .env.example with CHANGE_ME placeholders
completed: 2026-12-04
depends: -
requires: DR-GIT-01, NFR-SEC-01
est: 60
description: Create the folder structure from README "Planned project structure" (backend, frontend, database/migrations, infra, tests/postman, tests/jmeter, docs/evidence, docs/report) with .gitkeep files, plus .gitignore, .editorconfig and .env.example.
acceptance:
  - Tree matches the README planned structure and planning documents sit in docs/planning
  - .gitignore excludes .env, target/, node_modules/, IDE files and build output
  - .env.example holds placeholders only (CHANGE_ME), no real value
deliverables:
  - Directory skeleton, .gitignore, .editorconfig, .env.example
```

```task
id: T0-003
title: Verify tool versions and availability, pin versions
owner: YV
support: YW
priority: P0
status: COMPLETED
evidence: Pinned all TECH_RULES s2/s13.1 versions: pulled postgres:17 (17.12) and jenkins/jenkins:lts-jdk21 (2.580.3, Temurin 21.0.13.1+2-LTS); verified manifests for sonarqube:26.11.0.134175-community and releases-docker.jfrog.io/jfrog/artifactory-oss@sha256:7c5db680e7361a9f1f7e0fe7ced10cb1928900b9c8c1a70e114a4cb244ce7dee; resolved Spring Boot 4.1.3 BOM (JUnit 6.0.3), JaCoCo 0.8.16, Maven 3.9.16, JMeter 5.6.3, and npm packages; confirmed CD-008.
completed: 2026-12-04
depends: -
requires: DR-MVN-01, DR-ART-01, DR-SNR-01, DR-JEN-01, DR-INF-01
est: 120
description: Verify and pin real versions and image tags: Spring Boot 4.1.x and its JUnit generation (D-01), Artifactory OSS image availability (D-22), SonarQube Community edition (branch analysis, PostgreSQL 17 support, D-12 impact), Jenkins LTS, PostgreSQL 17, Node LTS, JMeter. Record results in TECH_RULES section 2 and 13.
acceptance:
  - Every row of the TECH_RULES section 2 "Pinned" column is filled with a version that was actually pulled or resolved
  - Artifactory OSS image can be pulled, or the D-22 fallback is chosen and logged
  - SonarQube branch-analysis limitation (CD-008) is confirmed or refuted and logged
  - Any change to D-01, D-12 or D-22 is entered in the Change and Decision Log
deliverables:
  - Updated TECH_RULES sections 2 and 13, Change and Decision Log entries
```

```task
id: T0-002
title: Confirm decision log and proposed corrections
owner: YV
support: SK, YW, VK
priority: P0
status: COMPLETED
evidence: Confirmed D-01..D-25 in DESIGN s14, approved CD-001..CD-013 in todo.md, updated PRD s6/s11 and DESIGN s3.2/s14, and verified validate passes.
completed: 2026-12-04
depends: T0-003
requires: NFR-MNT-02, DOC-01
est: 60
description: The team reviews DESIGN section 14 decisions D-01..D-25 and the proposed corrections CD-001..CD-013 at the end of this file, marks each CONFIRMED or replaced, and updates every affected document in one pull request.
acceptance:
  - Each D-xx in DESIGN section 14 is marked CONFIRMED or replaced
  - Each CD-xx has status APPROVED or REJECTED; approved corrections are applied to PRD, DESIGN, TECH_RULES, todo and README
  - python docs/planning/next_task.py validate passes after the edits
deliverables:
  - Updated DESIGN section 14, PRD section 11 team table, resolved Change and Decision Log
```

```task
id: T0-004
title: Docker Compose - PostgreSQL with three databases
owner: YV
support: SK, YW
priority: P0
status: COMPLETED
evidence: Verified postgres:17.12 healthy on 127.0.0.1:5432, 3 DBs/roles created (frauddb/fraud_app, frauddb_test/fraud_test, sonarqube/sonar) with cross-DB CONNECT denied, and data persisted across docker compose down/up.
completed: 2026-12-04
depends: T0-001, T0-003
requires: DR-INF-01, FR-DB-01
est: 90
description: Create infra/docker-compose.yml service postgres (profile db) with an init script creating databases frauddb, frauddb_test, sonarqube and separate roles (D-12), named volume, health check, port bound to 127.0.0.1, secrets from .env.
acceptance:
  - docker compose --profile db up -d reaches healthy (pg_isready)
  - The three databases and three roles exist and each role cannot access the others' databases
  - Data survives docker compose down and up; port 5432 listens on 127.0.0.1 only
deliverables:
  - infra/docker-compose.yml (postgres service), infra/postgres/init script
```

```task
id: T0-005
title: Docker Compose - SonarQube
owner: YV
support: SK, YW
priority: P0
status: COMPLETED
evidence: Added sonarqube:26.11.0.134175-community (profile sonar) to infra/docker-compose.yml on 127.0.0.1:9000; verified UP, changed default admin password, generated GLOBAL_ANALYSIS_TOKEN stored in git-ignored .env, and verified token/settings persist across restart.
completed: 2026-12-04
depends: T0-004
requires: DR-INF-01, DR-SNR-01
est: 90
description: Add SonarQube (profile sonar) using the sonarqube database, named volumes, health check, port 9000 on 127.0.0.1, and the WSL2 vm.max_map_count requirement documented in TECH_RULES section 13.
acceptance:
  - SonarQube reports status UP and the admin password has been changed from the default
  - A project token can be generated and stored outside the repository
  - Restarting the container keeps projects and settings
deliverables:
  - SonarQube service in infra/docker-compose.yml, startup notes
```

```task
id: T0-006
title: Docker Compose - Artifactory OSS and Maven repository
owner: YV
support: SK, YW
priority: P0
status: COMPLETED
evidence: Added Artifactory OSS 7.161.26 (amd64 digest + PostgreSQL backend) to infra/docker-compose.yml and init script; verified healthy on 127.0.0.1:8082, created fraud-detection-maven-local and non-admin deployer user, verified PUT 201 and GET 200 as deployer and 401 unauthenticated.
completed: 2026-12-04
depends: T0-001, T0-003
requires: DR-INF-01, DR-ART-01
est: 120
description: Add Artifactory OSS (profile artifactory, port 8082 on 127.0.0.1, named volume, health check), create the Maven local repository fraud-detection-maven-local (D-13) and a least-privilege deployer user.
acceptance:
  - UI opens on 127.0.0.1:8082 and the repository fraud-detection-maven-local exists with Maven layout
  - A deployer user can deploy and resolve in that repository only and is not an admin
  - A manually uploaded test file is retrievable with credentials, and unauthenticated download is refused
deliverables:
  - Artifactory service in infra/docker-compose.yml, setup notes (no passwords)
```

```task
id: T0-007
title: Docker Compose - Jenkins image and service
owner: YV
support: VK, YW
priority: P0
status: COMPLETED
evidence: Built fraud-jenkins:2.580.3-lts-jdk21 with plugins.txt and init admin Groovy script; verified healthy on 127.0.0.1:8090, admin auth OK, Temurin 21.0.13.1+2-LTS, postgres:5432 and sonarqube:9000 reachable by service name, and no docker.sock mount.
completed: 2026-12-04
depends: T0-001, T0-003
requires: DR-INF-01, DR-JEN-01
est: 150
description: Build infra/jenkins image from jenkins/jenkins:lts-jdk21 with pinned plugins (Pipeline, Git, Credentials, SonarQube Scanner, JUnit, JaCoCo, Timestamper), service jenkins (profile jenkins), port 8090 on 127.0.0.1, jenkins_home volume, on the frauddetection-net network, Docker socket not mounted.
acceptance:
  - Jenkins starts, an admin is created, and JDK 21 and the Maven Wrapper work inside a test job
  - A test job can reach postgres:5432, sonarqube:9000 and artifactory by service name
  - Restarting keeps jobs and credentials; no docker.sock mount exists in the Compose file
deliverables:
  - infra/jenkins/Dockerfile, plugin list, Jenkins service in infra/docker-compose.yml
```

```task
id: T0-008
title: Environment and secrets policy
owner: YV
support: YW, SK
priority: P0
status: COMPLETED
evidence: Verified all TECH_RULES s13.3 variables in .env.example have CHANGE_ME, documented secret generation, Jenkins credential IDs (sonar-token, artifactory-credentials, fraud-test-db) and scan checklist in docs/infra/SECRETS_POLICY.md, and ran git grep secret check with 0 real secrets found.
completed: 2026-12-04
depends: T0-001
requires: NFR-SEC-01, DR-JEN-02
est: 60
description: Make .env.example list every variable of TECH_RULES section 13.3, document secret generation (openssl rand -base64 48), define the Jenkins credential IDs (sonar-token, artifactory-credentials, fraud-test-db) and a manual secret-scan checklist.
acceptance:
  - Every variable in TECH_RULES section 13.3 appears in .env.example with a CHANGE_ME placeholder
  - A grep-based secret check on the repository returns nothing real
  - Credential IDs and who creates each secret are documented
deliverables:
  - Updated .env.example, secrets section in docs (no secrets)
```

```task
id: T0-009
title: Host setup guide for Windows with Docker Desktop and WSL2
owner: YV
support: VK, SK, YW
priority: P0
status: COMPLETED
evidence: VK verified vm.max_map_count=262144, fraud-postgres and fraud-sonarqube (v26.11.0.134175) UP; SK verified HOST_SETUP.md on Windows/WSL2 (vm.max_map_count=262144, stopped local postgresql-x64-17, converted init script CRLF->LF, fraud-postgres healthy on 127.0.0.1:5432 with frauddb/frauddb_test/sonarqube/artifactory)
completed: 2026-12-04
depends: T0-001
requires: DR-INF-02
est: 60
description: Document and test host setup: WSL2 memory cap in .wslconfig, vm.max_map_count, Docker Desktop resources, Compose profiles for staged startup, JDK 21, Node LTS, Git. Each other member follows the guide on their own machine.
acceptance:
  - SK and VK each ran the guide on their own machine and brought up the db profile
  - SonarQube starts on a machine that followed the vm.max_map_count step
  - Troubleshooting notes cover the failures that were actually hit
deliverables:
  - Host setup and troubleshooting guide (README section or docs page)
```

```task
id: T0-010
title: Measure infrastructure footprint and document minimum requirements
owner: YV
support: VK, YW
priority: P0
status: COMPLETED
evidence: Measured all 4 containers with docker stats --no-stream (postgres 122.2 MiB, jenkins 411.1 MiB, sonarqube 1.536 GiB, artifactory 4.163 GiB; ~6.23 GiB total); documented minimum host requirements and staged startup in docs/infra/INFRASTRUCTURE_FOOTPRINT.md and updated TECH_RULES s13.2.
completed: 2026-12-04
depends: T0-004, T0-005, T0-006, T0-007
requires: DR-INF-02
est: 90
description: Measure RAM/CPU of each service idle and during a Maven build with docker stats, determine a practical staged startup order and the minimum host resources, and replace the TECH_RULES planning hypotheses with measured values.
acceptance:
  - Table of measured idle and peak RAM/CPU per service with the host specification
  - Minimum host requirement and staged startup procedure documented from the measurements
  - TECH_RULES section 13.2 hypotheses replaced by measured numbers
deliverables:
  - Measurement table in docs, updated TECH_RULES section 13.2
```

```task
id: T0-011
title: GitHub repository and Git workflow setup
owner: YV
support: VK, SK
priority: P0
status: COMPLETED
evidence: Added .github/pull_request_template.md and docs/infra/GIT_WORKFLOW.md; recorded CD-014 team rule in todo.md (all 4 members work directly on main with separate Conventional Commits and git pull --rebase).
completed: 2026-12-04
depends: T0-001
requires: DR-GIT-01
est: 75
description: Create the GitHub repository, push the skeleton, give all four members access, protect main (PR plus review) where the plan allows, add a pull request template with acceptance checklist, and apply the TECH_RULES section 11 conventions.
acceptance:
  - All four members pushed a feature branch and merged a pull request reviewed by another member
  - main rejects direct pushes, or the team rule is recorded in the Change and Decision Log if the plan does not allow protection
  - Pull request template and commit convention are in the repository
deliverables:
  - GitHub repository, .github/pull_request_template.md
```

```task
id: T0-013
title: Phase 0 gate
owner: YV
support: SK, VK, YW
priority: P0
status: COMPLETED
evidence: Phase 0 gate passed: all 4 services healthy and bound to 127.0.0.1 only (postgres:5432 accepting connections, sonarqube:9000 UP 26.11.0.134175, artifactory:8082 ping OK, jenkins:8090 /login HTTP 200); secret scan 0 hits; next_task.py validate 0 errors.
completed: 2026-12-04
depends: T0-002, T0-004, T0-005, T0-006, T0-007, T0-008, T0-009, T0-010, T0-011
requires: DR-INF-01, DR-INF-02
est: 45
description: Verify the whole development environment from a clean start.
acceptance:
  - All four services start from documented commands, are healthy and are reachable only on 127.0.0.1
  - Repository, decisions, secrets policy and pinned versions are in place; no secret is committed
  - Evidence recorded (docker compose ps, health outputs)
deliverables:
  - Gate evidence note in the task evidence field
```

### Enhancements (P1)

```task
id: T0-012
title: Install and pin Postman and JMeter
owner: SK
support: YW, VK, YV
priority: P1
status: COMPLETED
evidence: Verified Postman 11.70.6, installed Microsoft OpenJDK 21.0.13.1+2-LTS and Apache JMeter 5.6.3, ran trivial JMeter plan in non-GUI mode (1 sample, 0% error, JTL written), and pinned versions in TECH_RULES section 2
completed: 2026-12-04
depends: T0-001
requires: NFR-TST-03, NFR-PERF-01
est: 45
description: Install Postman and Apache JMeter on the QA machine, record versions in TECH_RULES section 2, and verify JMeter runs in non-GUI mode.
acceptance:
  - Versions recorded in TECH_RULES section 2
  - A trivial JMeter plan runs in non-GUI mode and writes a result file
deliverables:
  - Updated tooling notes
```

---

## Phase 1 — Backend foundation, database and authentication

### Mandatory (P0)

```task
id: T1-001
title: Maven project, wrapper and build plugins
owner: SK
support: YV, YW
priority: P0
status: COMPLETED
evidence: Created backend/pom.xml (Boot 4.1.3, Java 21, allowed deps, Surefire/Failsafe/JaCoCo 0.8.16/Enforcer 3.5.0/Sonar 5.9.0.7382/Spring Boot repackage, ../database/migrations->db/migration, Artifactory distributionManagement) and Maven Wrapper 3.3.2 (Maven 3.9.16); verified ./mvnw -B -ntp clean verify, -DskipUnitTests=true, -DskipITs=true, executable JAR, and target/site/jacoco/jacoco.xml
completed: 2026-12-04
depends: T0-013
requires: DR-MVN-01, DR-TST-01
est: 120
description: Create backend/pom.xml and Maven Wrapper per TECH_RULES section 12 - Boot parent, Java 21, allowed dependencies only, compiler, surefire, failsafe, JaCoCo (report now, enforcement in T6-001), repackage, enforcer, Sonar plugin, resources mapping ../database/migrations to db/migration, distributionManagement properties.
acceptance:
  - ./mvnw -B clean verify succeeds on a clean checkout on two machines
  - Executable JAR is produced by package; enforcer fails on Java below 21
  - -DskipUnitTests and -DskipITs flags work; JaCoCo report is generated
deliverables:
  - backend/pom.xml, mvnw, mvnw.cmd, .mvn/
```

```task
id: T1-002
title: Spring Boot application skeleton and common module
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Created 12-module package skeleton, common module (ClockConfig, RequestIdFilter with MDC, baseline SecurityConfig), application/dev/test/prod YAML profiles, RequestIdFilterTest (2/2) and HealthCheckIT (1/1) against PostgreSQL 17.12 frauddb_test; ./mvnw -B -ntp clean verify green (BUILD SUCCESS)
completed: 2026-12-04
depends: T1-001
requires: NFR-MNT-01, FR-DB-01
est: 120
description: Create the application class, package skeleton for all modules (DESIGN 2.3), common module (Clock bean, request-id filter with MDC, Jackson settings), profile files dev/test/prod, Hikari config, Flyway locations, ddl-auto=validate, actuator health with show-details=never.
acceptance:
  - Application starts against frauddb and GET /actuator/health returns {"status":"UP"} with no details
  - Packages exist for all modules; no module imports another yet
  - X-Request-Id is accepted or generated and appears in logs
deliverables:
  - backend/src/main (application class, common package, application*.yml)
```

```task
id: T1-003
title: Migration V1 - users and customer_profiles with entities
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Created database/migrations/V1__create_users_and_customer_profiles.sql (DESIGN 5.2, uq_users_email_lower), UserRole, User, UserRepository, CustomerProfile (plain UUID userId), CustomerProfileRepository, and V1MigrationIT; added spring-boot-starter-flyway for Boot 4; ./mvnw -B -ntp clean verify green (3 unit + 3 IT passed against PostgreSQL 17.12 frauddb_test)
completed: 2026-12-04
depends: T1-002
requires: FR-DB-01, FR-DB-02, FR-AUTH-01
est: 90
description: Write database/migrations/V1__create_users_and_customer_profiles.sql exactly as DESIGN 5.2 (including unique index on lower(email)) and the auth/customer entities that map it.
acceptance:
  - Migration matches DESIGN 5.2 column for column including CHECK and defaults
  - Application starts with ddl-auto=validate and flyway_schema_history shows V1
  - Case-differing duplicate emails are rejected by the database
deliverables:
  - V1 SQL file, User and CustomerProfile entities and repositories
```

```task
id: T1-004
title: Migration V2 - transactions and risk_assessments
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Created database/migrations/V2__create_transactions_and_risk_assessments.sql (all 6 transaction indexes, CHECK constraints, UNIQUE(transaction_id) on risk_assessments) and V2MigrationIT; ./mvnw -B -ntp clean verify green (3 unit + 4 IT passed against frauddb_test)
completed: 2026-12-04
depends: T1-003
requires: FR-DB-01, FR-DB-02, FR-TXN-01, FR-RSK-03
est: 75
description: Write V2 exactly as DESIGN 5.2 including every index and CHECK, UNIQUE(transaction_id) on risk_assessments.
acceptance:
  - All six transaction indexes and all CHECK constraints exist as specified
  - Application still starts and applies V1 and V2 on an empty database
deliverables:
  - V2 SQL file
```

```task
id: T1-005
title: Migration V3 - rule configuration tables and seed
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Created database/migrations/V3__create_rule_configuration_and_seed.sql (fraud_rule_configurations, risk_classification_config, PRD Appendix A seed, threshold CHECK constraint) and V3MigrationIT; ./mvnw -B -ntp clean verify green (5 ITs passed against frauddb_test)
completed: 2026-12-04
depends: T1-004
requires: FR-DB-01, FR-CFG-01, FR-CFG-02
est: 60
description: Write V3 creating fraud_rule_configurations and risk_classification_config and seeding values exactly equal to PRD Appendix A and DESIGN 5.4.
acceptance:
  - Seed rows equal PRD Appendix A weights, parameters and thresholds exactly
  - CHECK constraint enforces 1 <= suspicious_min < high_risk_min <= 100
deliverables:
  - V3 SQL file
```

```task
id: T1-006
title: Migration V4 - alerts, cases, investigation and notifications
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Created database/migrations/V4__create_alerts_cases_investigation_notifications.sql (fraud_alerts, fraud_cases with identity case_number, investigation_notes with 1..2000 CHECK, investigation_status_history, notifications) and V4MigrationIT; ./mvnw -B -ntp clean verify green (6 ITs passed against frauddb_test)
completed: 2026-12-04
depends: T1-005
requires: FR-DB-01, FR-DB-02, FR-ALR-01, FR-INV-02, FR-INV-03, FR-CAS-01, FR-NTF-01
est: 90
description: Write V4 creating fraud_alerts, fraud_cases (identity case_number), investigation_notes, investigation_status_history, notifications with all constraints and indexes from DESIGN 5.2.
acceptance:
  - Tables, uniques (one alert per transaction, one case per alert), CHECKs and indexes match DESIGN 5.2
  - Notes length CHECK 1..2000 is enforced by the database
deliverables:
  - V4 SQL file
```

```task
id: T1-007
title: Migration V5 - audit_logs
owner: SK
support: YW
priority: P0
status: COMPLETED
evidence: Created database/migrations/V5__create_audit_logs.sql (identity id, nullable actor columns, jsonb details, 3 indexes) and V5MigrationIT; ./mvnw -B -ntp clean verify green (7 ITs passed across V1..V5 against frauddb_test)
completed: 2026-12-04
depends: T1-006
requires: FR-AUD-01, FR-DB-02
est: 40
description: Write V5 creating audit_logs (identity id, nullable actor columns, jsonb details) and its three indexes.
acceptance:
  - Table and indexes match DESIGN 5.2; application applies V1..V5 on an empty database
deliverables:
  - V5 SQL file
```

```task
id: T1-009
title: Integration-test infrastructure
owner: VK
support: YV
priority: P0
status: COMPLETED
evidence: ./mvnw -B -ntp clean verify green on frauddb_test: 7 unit tests (MutableClockTest, TestJwtHelperTest, TestDataBuildersTest, RequestIdFilterTest, BuildSmokeTest) and 13 ITs (HealthCheckIT + IntegrationTestFoundationIT: 10x repeated isolation, Appendix A config restoration, deterministic MutableClock advance/reset, BCrypt strength 4) passed; JaCoCo report generated.
completed: 2026-12-04
depends: T1-002
requires: NFR-TST-01, FR-DB-01
est: 150
description: Build the shared IT foundation per TECH_RULES section 10.2 - base class on frauddb_test via SPRING_DATASOURCE_URL, MutableClock test bean, database cleaner (truncate all tables except config tables, restore Appendix A defaults), builders for users/customers/transactions, JWT helper, single-threaded Failsafe, test profile with BCrypt strength 4.
acceptance:
  - A sample IT runs in ./mvnw verify, is isolated, and repeats green ten times in a row
  - Cleaner restores configuration defaults after a test that changes them
  - Clock can be moved forward deterministically in a test
deliverables:
  - backend/src/test support package, test application-test.yml
```

```task
id: T1-008
title: Migration verification tests
owner: VK
support: SK
priority: P0
status: COMPLETED
evidence: ./mvnw -B -ntp clean verify green on frauddb_test: 27 unit tests and 29 ITs passed, including MigrationSchemaIT (8 tests proving empty-schema V1-V5 apply, CHECK rejections for status/type/classification/amount<=0/score>100/threshold ordering/rule code/weight/note length, case-insensitive unique email, one alert per transaction) and RuleConfigSeedIT (2 tests proving exact PRD Appendix A seed equality on fresh V3 migration and failure on any mutation).
completed: 2026-12-04
depends: T1-007, T1-009
requires: NFR-TST-01, FR-DB-01
est: 90
description: Integration tests proving the schema: CHECK violations rejected (invalid status, amount <= 0, score > 100, threshold ordering), case-insensitive unique email, one alert per transaction, seeds equal Appendix A, migrations apply cleanly to an empty database.
acceptance:
  - Each constraint named above has a test that proves rejection
  - Seed-equality test fails if any Appendix A value changes
deliverables:
  - MigrationSchemaIT and seed test classes
```

```task
id: T1-010
title: Error model and global exception handling
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Implemented ErrorCode (exact 16 DESIGN s10.1 codes), ApiError (RFC 7807), ApiException, GlobalExceptionHandler (application/problem+json with requestId, no stack trace on 500), and PageResponse; ./mvnw -B -ntp test passed (15 tests, 0 failures).
completed: 2026-12-04
depends: T1-002
requires: NFR-SEC-02
est: 120
description: Implement ApiError (RFC 7807 fields), ErrorCode enum with every code in DESIGN 10.1, ApiException, GlobalExceptionHandler for validation, malformed JSON, unauthenticated, forbidden, conflicts, lock timeout and unknown errors, PageResponse record.
acceptance:
  - Every error response is application/problem+json with requestId and no stack trace
  - Unit tests cover each handler mapping including a 500 that hides internals
  - ErrorCode contains exactly the codes of DESIGN 10.1
deliverables:
  - common error package and tests
```

```task
id: T1-011
title: Security framework - filter chain, JWT, RBAC, CORS
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Implemented SecurityConfig (DESIGN s4.2 routes, stateless JWT HS256, JSON 401/403 Problem handlers, exact-origin CORS, nosniff/DENY/no-store headers, BCryptEncoder), JwtProperties (>= 32-byte startup check), JwtTokenService, and JwtRoleAuthenticationConverter; ./mvnw -B -ntp test passed (23 tests, 0 failures).
completed: 2026-12-04
depends: T1-010
requires: FR-AUTH-05, NFR-SEC-03, NFR-SEC-01
est: 180
description: Implement the stateless SecurityFilterChain with the DESIGN 4.2 route table, HS256 JwtEncoder/JwtDecoder from APP_JWT_SECRET (startup fails if shorter than 32 bytes), JwtAuthenticationConverter mapping role to ROLE_x, JSON 401/403 handlers, exact-origin CORS, security headers, BCrypt bean from app.security.bcrypt-strength.
acceptance:
  - Anonymous gets 401, wrong role gets 403, public routes are open, per DESIGN 4.2
  - Application refuses to start with a secret shorter than 32 bytes or none
  - CORS rejects an unlisted origin; security headers present; CSRF disabled
deliverables:
  - common security package, SecurityConfig tests
```

```task
id: T1-015
title: Audit write module
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented AuditAction (14 DESIGN s9 actions), append-only AuditLog entity, AuditLogRepository (no update/delete), AuditDetailsSanitizer, AuditCommand, AuditService (record + REQUIRES_NEW recordInNewTransaction), AuditDetailsSanitizerTest, AuditServiceTest, AuditServiceIT; ./mvnw -B -ntp clean verify green (20 ITs passed)
completed: 2026-12-04
depends: T1-007
requires: FR-AUD-01
est: 90
description: Implement AuditLog entity, AuditAction enum (every action in DESIGN 9), AuditService.record with details sanitizer and a REQUIRES_NEW variant, repository with no update/delete methods.
acceptance:
  - Sanitizer drops keys containing password, hash, token or secret (unit-tested)
  - No code path updates or deletes audit rows; REQUIRES_NEW variant survives a rollback (test)
deliverables:
  - audit package (entity, service, repository) and tests
```

```task
id: T1-012
title: Customer registration and reference locations
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented POST /api/v1/auth/register, GET /api/v1/reference/locations, PasswordPolicyValidator (8-72 bytes, letter+digit), AllowedLocationValidator, CustomerProvisioningService, RegistrationService (role forced CUSTOMER, case-insensitive 409, USER_REGISTERED audit), plus unit and integration tests (RegistrationAndLocationsIT); ./mvnw -B -ntp clean verify green (34 ITs passed)
completed: 2026-12-04
depends: T1-003, T1-011, T1-015
requires: FR-AUTH-01, FR-AUTH-03
est: 150
description: Implement A1 POST /auth/register and A4 GET /reference/locations per DESIGN 10.3 and PRD 5.1 - role forced CUSTOMER, unknown fields ignored, password policy including 72-byte limit, case-insensitive unique email (409), registeredLocation validated against PRD Appendix B, customer profile created in the same transaction, audit USER_REGISTERED.
acceptance:
  - A client-supplied role has no effect and the created user is always CUSTOMER
  - Weak passwords, bad emails, unknown locations and duplicate emails (any case) return the specified errors
  - Unit and integration tests cover success and every failure
deliverables:
  - auth register flow, reference endpoint and tests
```

```task
id: T1-013
title: Login and current-user endpoints
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Implemented POST /api/v1/auth/login and GET /api/v1/auth/me (LoginService, CustomerQueryService, LoginRequest/Response, CurrentUserResponse) with dummy hash compare, lastLoginAt update, LOGIN_SUCCESS/LOGIN_FAILURE (REQUIRES_NEW) audit, and Clock-aligned JwtDecoder; unit tests and AuthLoginIT passed against frauddb_test.
completed: 2026-12-04
depends: T1-011, T1-012
requires: FR-AUTH-02
est: 120
description: Implement A2 POST /auth/login and A3 GET /auth/me - JWT with iss/sub/role/iat/exp (60 min), identical 401 for unknown email, wrong password and disabled account (dummy hash compare for unknown email), lastLoginAt update, audit LOGIN_SUCCESS and LOGIN_FAILURE (failure in a separate transaction).
acceptance:
  - Wrong email and wrong password responses are byte-identical apart from requestId/timestamp
  - Token claims match DESIGN 4.1; /auth/me returns customerId for customers and null for admins
  - LOGIN_FAILURE audit row persists even though the request fails
deliverables:
  - login service, controller, token service and tests
```

```task
id: T1-014
title: Administrator bootstrap runner
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented BootstrapAdminProperties, AdminBootstrapService, AdminBootstrapRunner (ApplicationRunner), UserRepository.existsByRole, AdminBootstrapRunnerTest (3/3 including OutputCapture password-leak check), and AdminBootstrapIT (idempotency + ADMIN_BOOTSTRAPPED audit); ./mvnw -B -ntp clean verify green (35 ITs passed)
completed: 2026-12-04
depends: T1-003, T1-011, T1-015
requires: FR-AUTH-04
est: 75
description: Implement AdminBootstrapRunner per DESIGN 4.5 - create an ADMIN from APP_BOOTSTRAP_ADMIN_* only when none exists and values are valid, audit ADMIN_BOOTSTRAPPED, warn once otherwise, never log the password.
acceptance:
  - Creates exactly one admin on first start and does nothing on later starts
  - Weak or missing credentials create no admin and log a warning without the password
  - Test proves the password never appears in captured logs
deliverables:
  - AdminBootstrapRunner and tests
```

```task
id: T1-016
title: Customer profile endpoint and current-customer resolver
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Implemented UserQueryService, CurrentCustomerProvider (sub->users.id->customer_profiles.id), CustomerProfileResponse, CustomerProfileService, and GET /api/v1/customer/profile; unit tests and CustomerProfileIT passed against frauddb_test.
completed: 2026-12-04
depends: T1-013
requires: FR-CUS-01, FR-AUTH-05
est: 90
description: Implement C1 GET /customer/profile and CurrentCustomerProvider (token sub to users.id to customer_profiles.id) used by every customer endpoint; customer module services exposed to other modules per TECH_RULES 3.2.
acceptance:
  - Customer gets own profile; admin token gets 403; no token gets 401
  - CurrentCustomerProvider is the only place that resolves the customer id
deliverables:
  - customer module (controller, service, resolver) and tests
```

```task
id: T1-019
title: Authentication and RBAC integration tests
owner: VK
support: SK
priority: P0
status: COMPLETED
evidence: ./mvnw -B -ntp clean verify green on frauddb_test: 43 unit tests and 50 ITs passed, including AuthIT (5 tests proving role-injection on register ignored, case-insensitive unique email/password policy/allowed location validation, identical 401 for unknown/wrong-password/disabled login, idempotent admin bootstrap and login, customer profile) and RbacIT (7 tests proving public routes, 401 on anonymous/expired/tampered/wrong-secret/malformed/wrong-issuer tokens, 403 for customer-on-admin and admin-on-customer routes, security headers and exact-origin CORS).
completed: 2026-12-04
depends: T1-013, T1-014, T1-016, T1-009
requires: NFR-TST-01, FR-AUTH-01, FR-AUTH-02, FR-AUTH-03, FR-AUTH-04, FR-AUTH-05
est: 150
description: Integration tests for register, login, me, bootstrap and RBAC including role-escalation attempt, expired/tampered/wrong-issuer tokens, admin route with customer token, public routes.
acceptance:
  - Role injection on register is proven ineffective
  - Expired, tampered and wrong-issuer tokens all return 401
  - Customer token on an admin route returns 403; all tests pass in ./mvnw verify
deliverables:
  - AuthIT, RbacIT test classes
```

```task
id: T1-020
title: Phase 1 gate
owner: YV
support: SK, VK, YW
priority: P0
status: COMPLETED
evidence: Phase 1 gate passed: ./mvnw -B -ntp clean verify green (50 ITs + unit tests, 0 failures); packaged JAR booted against frauddb applying Flyway V1..V5 and returning /actuator/health UP; TECH_RULES s3.2 boundary check & secret scan 0 violations; JaCoCo baseline: LINE 560/631 (88.7%), INSTRUCTION 2420/2691 (89.9%), BRANCH 99/150 (66.0%), CLASS 51/51 (100.0%).
completed: 2026-12-04
depends: T1-001, T1-002, T1-003, T1-004, T1-005, T1-006, T1-007, T1-008, T1-009, T1-010, T1-011, T1-012, T1-013, T1-014, T1-015, T1-016, T1-019
requires: FR-DB-01, NFR-MNT-01
est: 45
description: Verify Phase 1 from a clean checkout.
acceptance:
  - ./mvnw -B clean verify is green on a clean checkout; application boots against frauddb with V1..V5
  - Module dependency rules (TECH_RULES 3.2) reviewed with no violation; no secret committed
  - Coverage baseline recorded in the evidence field
deliverables:
  - Gate evidence note
```

### Enhancements (P1)

```task
id: T1-017
title: Reject disabled accounts on every request
owner: YV
support: SK
priority: P1
status: COMPLETED
evidence: Added ActiveUserLookup port, updated JwtRoleAuthenticationConverter and SecurityConfig to reject disabled/missing accounts on every request, implemented ActiveUserLookup in UserQueryService, and verified with JwtRoleAuthenticationConverterTest, SecurityConfigTest (9/9), and AuthLoginIT/RbacIT/AuthorizationMatrixIT (11/11).
completed: 2026-12-05
depends: T1-013, T1-016
requires: FR-AUTH-06
est: 60
description: The JwtAuthenticationConverter reloads the user on each request and rejects disabled accounts, so an existing token stops working immediately; login of a disabled account returns the generic 401.
acceptance:
  - A valid token of a user disabled in the database returns 401 on the next request
  - Test covers token before and after disabling
deliverables:
  - Converter change and tests
```

```task
id: T1-018
title: Login throttling
owner: SK
support: YV
priority: P1
status: COMPLETED
evidence: Implemented 5-failure login throttling (15-min lockout, 429 ACCOUNT_LOCKED, ACCOUNT_LOCKED audit, reset on success, 401 for unknown emails) in LoginService, LoginServiceTest (4/4), and LoginThrottlingIT (2/2 using MutableClock); ./mvnw -B -ntp clean verify green (58 ITs passed)
completed: 2026-12-04
depends: T1-013, T1-015
requires: FR-AUTH-07
est: 90
description: Implement 5 consecutive failures lock for 15 minutes using users.failed_login_attempts and locked_until, return 429 ACCOUNT_LOCKED, reset on success, audit ACCOUNT_LOCKED, unknown emails still answer 401.
acceptance:
  - Sixth attempt within the lock returns 429 even with the right password; unlock after 15 minutes using the test clock
  - Unknown email responses never reveal account existence
deliverables:
  - Throttling logic and tests
```

---

## Phase 2 — Transaction management and simulation

### Mandatory (P0)

```task
id: T2-001
title: Transaction domain, normalization utility and repository
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Implemented TextNormalizer, Transaction entity and enums (TransactionType, TransactionStatus, RiskClassification, TransactionSource), and TransactionRepository; unit tests (TextNormalizerTest) and TransactionRepositoryIT (ddl-auto=validate against frauddb_test) passed.
completed: 2026-12-04
depends: T1-020
requires: FR-TXN-01
est: 90
description: Implement Transaction entity and enums (type, status, classification, source) mapping V2, the shared text-normalization utility (TECH_RULES 4.6), and TransactionRepository using the V2 indexes.
acceptance:
  - Entity validates against the schema (ddl-auto=validate) and persists all DESIGN 5.2 fields
  - Normalization unit tests cover case, padding and internal whitespace collapse
deliverables:
  - transaction domain, repository, normalization utility and tests
```

```task
id: T2-002
title: Risk assessment entity with typed JSON columns
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented RiskClassification, RuleEvidenceSnapshot, TriggeredRuleSnapshot, AssessmentConfigSnapshot (typed jsonb records, no raw Map in public types), immutable RiskAssessment entity, append-only RiskAssessmentRepository, and RiskAssessmentRepositoryIT (round-trip jsonb + no delete/update methods); ./mvnw -B -ntp clean verify green (52 ITs passed)
completed: 2026-12-04
depends: T1-020
requires: FR-RSK-03
est: 90
description: Implement immutable RiskAssessment entity and repository with typed records for triggered rules and configuration snapshot mapped to jsonb (no raw Map in public types).
acceptance:
  - Round-trip test stores and reloads triggeredRules and configSnapshot without loss
  - No update or delete method exists for assessments
deliverables:
  - risk domain, repository and tests
```

```task
id: T2-003
title: Temporary RiskEvaluator port and no-op stub
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Implemented RiskEvaluator port and TEMPORARY NoOpRiskEvaluator stub (score 0, NORMAL, APPROVED) with T3-012 Javadoc; ./mvnw -B -ntp test passed (48 tests, 0 failures).
completed: 2026-12-04
depends: T2-001
requires: FR-TXN-02
est: 40
description: Add the RiskEvaluator port and NoOpRiskEvaluator (score 0, NORMAL, APPROVED) exactly as DESIGN 3.3, annotated TEMPORARY with a reference to T3-012, which deletes it.
acceptance:
  - Stub carries a TEMPORARY comment and Javadoc referencing T3-012
  - README and API responses do not describe it as detection
deliverables:
  - RiskEvaluator, NoOpRiskEvaluator
```

```task
id: T2-004
title: Transaction processing pipeline skeleton with customer lock
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Implemented CustomerService.lockForUpdate (PESSIMISTIC_WRITE + SET LOCAL lock_timeout 10s), RiskAssessmentService, ProcessTransactionCommand, TransactionDetailResponse, and TransactionProcessingService.process; unit tests and TransactionProcessingIT (atomicity, rollback, and real 10s lock timeout -> 503 PROCESSING_BUSY) passed.
completed: 2026-12-04
depends: T2-001, T2-002, T2-003, T1-016
requires: FR-TXN-02, NFR-REL-01, FR-STS-01
est: 180
description: Implement TransactionProcessingService.process as ONE @Transactional method per DESIGN 3.1 steps 1-3, 10 and 12 - CustomerService.lockForUpdate (PESSIMISTIC_WRITE, SET LOCAL lock_timeout 10s, timeout maps to 503 PROCESSING_BUSY), server clock, normalization, persist transaction and assessment through the stub, return TransactionDetailResponse.
acceptance:
  - Lock is the first statement of the transaction; a held lock past 10 s yields 503 PROCESSING_BUSY (test)
  - A failure injected after persistence rolls back everything (no orphan assessment)
  - Mockito unit tests for orchestration and an integration test for atomicity pass
deliverables:
  - TransactionProcessingService, ProcessTransactionCommand, lock logic and tests
```

```task
id: T2-005
title: Create manual transaction endpoint
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Implemented CreateTransactionRequest (PRD s5.2 validation), CustomerTransactionController (POST /api/v1/customer/transactions -> 201), and CustomerTransactionControllerIT (spoofed fields ignored, all 8 validation rules -> VALIDATION_ERROR, admin 403, anon 401); passed against frauddb_test.
completed: 2026-12-04
depends: T2-004
requires: FR-TXN-01, FR-TXN-02, NFR-SEC-04
est: 120
description: Implement C5 POST /customer/transactions with validation from PRD 5.2 (amount 0.01-10,000,000.00 max 2 decimals, merchant 1-120 chars no control characters, type UPI or CARD, location from the allowed list); customerId from the token, timestamp from the server; returns 201 with the full result.
acceptance:
  - Client-supplied customerId, timestamp, status and score are ignored (test)
  - Every validation rule has a failing-input test returning VALIDATION_ERROR
  - 201 is returned with status, score and classification; admin token gets 403
deliverables:
  - controller, request/response DTOs, validation and tests
```

```task
id: T2-006
title: Customer transaction list and detail
owner: VK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented C3 GET /api/v1/customer/transactions and C4 GET /api/v1/customer/transactions/{transactionId} (CustomerTransactionQueryController, TransactionQueryService, TransactionPaginationHelper, TransactionSpecifications, TransactionResponse, RiskAssessmentQueryService). Verified ./mvnw -B -ntp clean verify green on frauddb_test (all unit tests and 65 ITs passed, including TransactionPaginationHelperTest and CustomerTransactionQueryIT proving customer scoping, filters, inclusive date bounds, pagination cap 100, sort whitelist 400 rejection, customer-safe detail view, and 404 on foreign transaction ID).
completed: 2026-12-04
depends: T2-004
requires: FR-TXN-03, NFR-PERF-02
est: 120
description: Implement C3 and C4 per DESIGN 10.4 - filters status, riskClassification, transactionType, from, to; pagination (max 100) and whitelisted sort; always scoped by customer id; foreign id returns 404.
acceptance:
  - Filters, pagination, sort whitelist (unknown sort field returns 400) and size cap 100 are tested
  - Customer B requesting customer A's transaction id gets 404
deliverables:
  - query service, controller, specification/queries and tests
```

```task
id: T2-007
title: Admin transaction search and detail
owner: VK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented D4 GET /api/v1/admin/transactions and D5 GET /api/v1/admin/transactions/{transactionId} (AdminTransactionQueryController, AdminTransactionQueryService, TransactionSpecifications.forAdmin, TransactionDetailResponse.forAdmin) plus cross-module batch lookups (CustomerQueryService.findNamesByIds & findIdsByNameOrEmail capped at 200 via UserQueryService, zero cross-module joins or customer repo/entity imports in transaction). Verified 0 module boundary violations and ./mvnw -B -ntp clean verify green on frauddb_test (55 unit tests and 68 ITs passed, including AdminTransactionQueryServiceTest and AdminTransactionQueryIT proving search by customer name/email/merchant/exact UUID, filters, whitelisted sort, pagination cap 100, full admin detail view, and 403 for customer token).
completed: 2026-12-04
depends: T2-006, T1-016
requires: FR-TXN-04
est: 150
description: Implement D4 and D5 - filters q (merchant, customer name/email, exact transaction id), status, classification, type, customerId, date range; customer name/email search resolves ids through CustomerQueryService.findIdsByNameOrEmail (limit 200), no cross-module join (TECH_RULES 3.2 rule 8); customerName filled by a batch lookup.
acceptance:
  - Searching by customer name, email, merchant and exact id returns the right rows
  - No repository or entity of the customer module is imported by the transaction module
  - Customer token gets 403; results paginated with whitelisted sort
deliverables:
  - admin transaction query service, controller and tests
```

```task
id: T2-008
title: Synthetic transaction generator
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Implemented SyntheticTransactionGenerator (22 DESIGN s7.3 merchants, log-uniform 50-5000 INR, 60/40 UPI/CARD, 90/10 familiar/allowed location, seedable Random); ./mvnw -B -ntp test passed (52 tests, 0 failures, 10k-sample distribution verified).
completed: 2026-12-04
depends: T1-020
requires: FR-SIM-03
est: 90
description: Implement SyntheticTransactionGenerator per DESIGN 7.3 - 22 merchants, log-uniform amount 50-5,000 with 2 decimals, 60/40 UPI/CARD, 90/10 familiar/random location, seedable Random.
acceptance:
  - With a fixed seed the output is reproducible; distributions are within tolerance over 10,000 samples
  - Amounts and locations always pass the create-transaction validation
deliverables:
  - generator class and unit tests
```

```task
id: T2-009
title: Simulation limits, per-customer cap and limits endpoint
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Implemented SimulationProperties (app.simulation.* bounds), TransactionQueryService.countSimulatedByCustomerId, SimulationCapService, and GET /api/v1/customer/simulator/limits; SimulationPropertiesTest and CustomerSimulatorLimitsIT passed against frauddb_test.
completed: 2026-12-04
depends: T2-008, T2-001
requires: FR-SIM-03
est: 75
description: Bind and validate app.simulation.* (DESIGN 7.1), count non-MANUAL transactions per customer through a transaction query service, implement C11 GET /customer/simulator/limits including simulatedCap and simulatedUsed.
acceptance:
  - Invalid configuration fails startup with a clear message
  - simulatedUsed counts only non-MANUAL transactions; limits endpoint matches DESIGN 10.4
deliverables:
  - properties class, cap service, controller and tests
```

```task
id: T2-010
title: Automatic simulation service and endpoints
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Implemented AutoSimulationService (bounded ThreadPoolTaskScheduler, IDLE/RUNNING/COMPLETED/STOPPED, all 3 409 conflicts, error handling, @PreDestroy shutdown, SIMULATION_STARTED/STOPPED audit) and POST /auto/start (202), POST /auto/stop, GET /auto/status; 60 unit tests and AutoSimulationControllerIT passed.
completed: 2026-12-04
depends: T2-005, T2-009
requires: FR-SIM-01, NFR-REL-02
est: 210
description: Implement AutoSimulationService per DESIGN 7.4 and C12-C14 - in-memory runs, bounded ThreadPoolTaskScheduler, states IDLE/RUNNING/COMPLETED/STOPPED, one run per customer, system-wide max, per-customer cap, errors stored in lastError, @PreDestroy shutdown, audit SIMULATION_STARTED/STOPPED.
acceptance:
  - Bounds and the three 409 codes (already running, capacity, cap) are enforced and tested
  - Run stops on completion, manual stop, cap and application shutdown without leaked threads
  - Generated transactions go through TransactionProcessingService with source AUTO_SIMULATION
deliverables:
  - AutoSimulationService, controller and tests
```

```task
id: T2-011
title: Simulation unit tests
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Added SimulationCapServiceTest (2/2) and expanded AutoSimulationServiceTest (3/3) using fake ThreadPoolTaskScheduler and fixed Clock covering all state transitions, 400/409 rejections, account-disable stop, mid-run cap stop, and shutdown without sleeps or Spring context; ./mvnw -B -ntp clean verify green (73 ITs passed)
completed: 2026-12-04
depends: T2-010
requires: NFR-TST-01, FR-SIM-03
est: 120
description: Mockito/JUnit tests for the generator, run state machine (fake scheduler and clock), bound rejections, stop on disable and shutdown.
acceptance:
  - Each state transition and each rejection code has a test; no sleeps
  - Tests run in ./mvnw test without Spring context or database
deliverables:
  - simulation unit test classes
```

```task
id: T2-012
title: Transaction and simulator API integration tests
owner: VK
support: YV
priority: P0
status: COMPLETED
evidence: Added TransactionApiIT (3 tests covering C5 manual create with spoofed-field/server-timestamp defense and validation/malformed 400s, C3/C4 customer list/detail + 404 ownership, D4/D5 admin search/detail + 404, and 401/403 across all transaction endpoints) and SimulatorApiIT (3 tests covering C11 limits & non-manual cap counting, C12-C14 auto-run start -> live generated>=1 status progress -> clean stop & audit, out-of-range 400s, 409 already-running, 401/403). Verified ./mvnw -B -ntp clean verify green on frauddb_test (all unit tests and 79 ITs passed).
completed: 2026-12-04
depends: T2-005, T2-007, T2-010
requires: NFR-TST-01, FR-TXN-02, FR-TXN-03, FR-TXN-04, FR-SIM-01
est: 150
description: Integration tests for create/list/detail (customer and admin), ownership 404, validation errors, server timestamp, simulator limits and automatic run lifecycle.
acceptance:
  - Success, validation, 401, 403 and 404 cases exist for every endpoint of this phase
  - Auto-run test starts, observes progress via status and stops cleanly
deliverables:
  - TransactionApiIT, SimulatorApiIT
```

```task
id: T2-013
title: Phase 2 gate
owner: YV
support: SK, VK
priority: P0
status: COMPLETED
evidence: Phase 2 gate passed: ./mvnw -B -ntp clean verify green (60 unit tests + 79 ITs, 0 failures; JaCoCo LINE 1281/1383 92.6%, INSTRUCTION 5928/6377 93.0%); E2E against frauddb verified manual txn (201) + auto-sim (202 -> COMPLETED generated=2 -> totalElements=3); NoOpRiskEvaluator is sole RiskEvaluator (TEMPORARY/T3-012); 0 boundary/secret violations.
completed: 2026-12-04
depends: T2-001, T2-002, T2-003, T2-004, T2-005, T2-006, T2-007, T2-008, T2-009, T2-010, T2-011, T2-012
requires: FR-TXN-02, FR-SIM-03
est: 45
description: Verify Phase 2 from a clean checkout.
acceptance:
  - ./mvnw -B clean verify green; manual transaction and automatic run work end to end against frauddb
  - The only risk evaluator is the documented TEMPORARY stub; boundary rules reviewed
deliverables:
  - Gate evidence note
```

---

## Phase 3 — Fraud detection engine and weighted risk scoring

### Mandatory (P0)

```task
id: T3-001
title: Fraud rule SPI and domain types
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented RuleCode, FraudRule, RuleContext, RuleResult, CandidateTransaction, CustomerSnapshot, HistoryEntry, ConfigSnapshot, TransactionHistoryPort in com.frauddetection.fraud.domain with zero imports from transaction; added FraudDomainTypesTest (3/3); ./mvnw -B -ntp clean verify green (79 ITs passed)
completed: 2026-12-04
depends: T2-013
requires: FR-FD-06
est: 75
description: Implement RuleCode, FraudRule, RuleContext, RuleResult, CandidateTransaction, CustomerSnapshot, HistoryEntry and the TransactionHistoryPort interface exactly as DESIGN 6.1 inside the fraud package.
acceptance:
  - fraud package compiles with no import of the transaction module
  - Types match DESIGN 6.1 signatures
deliverables:
  - fraud domain and port types
```

```task
id: T3-002
title: Transaction history port adapter
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Implemented JpaTransactionHistoryAdapter for all 6 TransactionHistoryPort methods with bounded V2-indexed queries in TransactionRepository; JpaTransactionHistoryAdapterIT verified inclusive window boundaries, approved vs all status filters, limits, and customer isolation against frauddb_test.
completed: 2026-12-04
depends: T3-001, T2-001
requires: NFR-PERF-02, FR-FD-06
est: 120
description: Implement transaction.service.JpaTransactionHistoryAdapter for all six port methods with window and limit bounds using the composite indexes; candidate is excluded because it is not yet persisted.
acceptance:
  - Each port method has an integration test including inclusive window boundary and status filters (approved vs all)
  - Queries are bounded (window and limit) and use the V2 indexes
deliverables:
  - adapter, repository queries and tests
```

```task
id: T3-003
title: Rule configuration entities and immutable snapshot reader
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented FraudRuleConfiguration (@Version), RiskClassificationConfig (@Version), RuleParams typed records, repositories, FraudRuleConfigReader returning immutable ConfigSnapshot, and FraudRuleConfigReaderIT (verifying PRD Appendix A seed and DESIGN s5.2 JSON shape); ./mvnw -B -ntp clean verify green (80 ITs passed)
completed: 2026-12-04
depends: T3-001, T1-005
requires: FR-CFG-01, FR-RSK-03
est: 120
description: Implement JPA entities for fraud_rule_configurations (with @Version) and risk_classification_config, typed parameter records per rule, and FraudRuleConfigReader returning an immutable ConfigSnapshot (rules plus thresholds).
acceptance:
  - Snapshot matches PRD Appendix A after migration and is immutable
  - Snapshot serializes to the config_snapshot JSON shape of DESIGN 5.2
deliverables:
  - fraud configuration package and tests
```

```task
id: T3-004
title: HIGH_VALUE rule
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented HighValueRule (DESIGN s6.2), FakeTransactionHistoryPort, and HighValueRuleTest (2/2 covering exact limit, +1 cent, customer history basis, and both bases); ./mvnw -B -ntp test green (74 tests)
completed: 2026-12-04
depends: T3-002, T3-003
requires: FR-FD-01
est: 90
description: Implement HIGH_VALUE per DESIGN 6.2 - absolute limit OR (history count >= minHistoryCount AND amount > factor x largest approved amount); evidence and reason strings exact.
acceptance:
  - Strict > at the limit and one cent above verified; customer-history basis and both bases tested
  - Unit tests with a fake history port cover every branch
deliverables:
  - HighValueRule and tests
```

```task
id: T3-005
title: REPEATED_TXN rule
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented RepeatedTxnRule (DESIGN s6.3) and RepeatedTxnRuleTest (2/2 covering inclusive window boundary, 1ms outside, 0% and >0% tolerance); ./mvnw -B -ntp test green (76 tests)
completed: 2026-12-04
depends: T3-002, T3-003
requires: FR-FD-02
est: 90
description: Implement REPEATED_TXN per DESIGN 6.3 - matches in window with same normalized merchant and amount within tolerance, count includes the current transaction, all statuses.
acceptance:
  - Exactly repeatCount triggers; one fewer does not; tolerance 0 percent and greater than 0 percent tested
  - Entry exactly windowSeconds old is counted, one millisecond older is not
deliverables:
  - RepeatedTransactionRule and tests
```

```task
id: T3-006
title: UNUSUAL_SPENDING rule
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented UnusualSpendingRule (DESIGN s6.4, odd/even median scale 2 HALF_UP, fallback threshold) and UnusualSpendingRuleTest (2/2); ./mvnw -B -ntp test green (78 tests)
completed: 2026-12-04
depends: T3-002, T3-003
requires: FR-FD-03
est: 100
description: Implement UNUSUAL_SPENDING per DESIGN 6.4 - median x deviationMultiplier when enough approved history, otherwise fallbackThreshold; median with even-count averaging, scale 2, HALF_UP.
acceptance:
  - Exactly minHistoryCount entries use MEDIAN basis; one fewer uses FALLBACK basis
  - Odd and even medians and strict > boundaries are tested
deliverables:
  - UnusualSpendingRule and tests
```

```task
id: T3-007
title: UNUSUAL_LOCATION rule
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented UnusualLocationRule (DESIGN s6.5, registered + approved lookback locations, excludes flagged/expired) and UnusualLocationRuleTest; ./mvnw -B -ntp test green (79 tests)
completed: 2026-12-04
depends: T3-002, T3-003
requires: FR-FD-04
est: 60
description: Implement UNUSUAL_LOCATION per DESIGN 6.5 - triggers when the normalized location is not the registered location or a location of an approved transaction in lookbackDays.
acceptance:
  - Registered location counts as known; case and padding differences do not trigger
  - Locations of blocked transactions do not become known
deliverables:
  - UnusualLocationRule and tests
```

```task
id: T3-008
title: HIGH_FREQUENCY rule
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented HighFrequencyRule (DESIGN s6.6, all statuses counted within inclusive window, strict > maxTransactions) and HighFrequencyRuleTest; ./mvnw -B -ntp test green (80 tests)
completed: 2026-12-04
depends: T3-002, T3-003
requires: FR-FD-05
est: 60
description: Implement HIGH_FREQUENCY per DESIGN 6.6 - count in window including current, all statuses, triggers when count > maxTransactions.
acceptance:
  - Exactly maxTransactions does not trigger; one more does; window boundary inclusive
deliverables:
  - HighFrequencyRule and tests
```

```task
id: T3-009
title: Fraud rule engine
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented FraudRuleEngine (evaluates enabled FraudRule beans in fixed RuleCode order, skips disabled rules) and FraudRuleEngineTest; ./mvnw -B -ntp clean verify green (81 ITs passed)
completed: 2026-12-04
depends: T3-004, T3-005, T3-006, T3-007, T3-008
requires: FR-FD-06
est: 90
description: Implement FraudRuleEngine collecting all FraudRule beans, evaluating only enabled rules in the fixed order HIGH_VALUE, REPEATED_TXN, UNUSUAL_SPENDING, UNUSUAL_LOCATION, HIGH_FREQUENCY.
acceptance:
  - Disabled rules are not evaluated (verified with a spy)
  - A test-double rule added as a bean is evaluated without any engine change
  - Evaluation order is fixed and tested
deliverables:
  - FraudRuleEngine and tests
```

```task
id: T3-010
title: Scoring engine, classifier and status mapper
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented ScreeningTransactionStatus, RiskScoringEngine (rawScore, min(100, rawScore), disabled rules skipped), RiskClassifier (configurable thresholds), TransactionStatusMapper, RiskScoringEngineTest, and RiskClassifierAndStatusMapperTest; ./mvnw -B -ntp clean verify green (80 ITs passed)
completed: 2026-12-04
depends: T3-003, T3-001
requires: FR-RSK-01, FR-RSK-02, FR-STS-01, FR-STS-02
est: 90
description: Implement RiskScoringEngine (rawScore = sum of weights of triggered enabled rules, riskScore = min 100), RiskClassifier using configurable thresholds, TransactionStatusMapper NORMAL to APPROVED, SUSPICIOUS to FLAGGED, HIGH_RISK to BLOCKED.
acceptance:
  - Scores 29/30/59/60/100 and raw above 100 (capped) classify correctly
  - Custom thresholds change the classification; status mapping tested for every class
deliverables:
  - scoring, classification and mapping classes and tests
```

```task
id: T3-011
title: Explanation builder, rule names and customer summaries
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented RuleMetadata (rule names and customer summaries), ExplanationBuilder (deterministic DESIGN s6.7 template, capped note, rule-based indicator sentence), and ExplanationBuilderTest; ./mvnw -B -ntp clean verify green (80 ITs passed)
completed: 2026-12-04
depends: T3-001, T3-010
requires: FR-RSK-03, FR-RSK-05
est: 75
description: Implement ExplanationBuilder producing the exact deterministic template of DESIGN 6.7 (including the capped note and the not-a-probability sentence) and the rule-name and customer-summary constants.
acceptance:
  - Output equals the DESIGN 6.7 template for zero, one and many triggered rules and for a capped score
  - Explanation always contains the "rule-based indicator, not a probability of fraud" sentence
deliverables:
  - ExplanationBuilder, constants and tests
```

```task
id: T3-012
title: Wire the engine into the pipeline and delete the stub
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Added RiskScreeningService orchestrating ConfigSnapshot/RuleContext/FraudRuleEngine/RiskScoringEngine/RiskClassifier/TransactionStatusMapper/ExplanationBuilder/RiskAssessmentService, wired TransactionProcessingService (via CustomerSummaryView), deleted RiskEvaluator/NoOpRiskEvaluator/NoOpRiskEvaluatorTest (0 remaining references), verified ./mvnw verify (84 unit + 81 IT green).
completed: 2026-12-04
depends: T3-009, T3-010, T3-011, T2-004, T2-002
requires: FR-RSK-03, FR-STS-02, FR-TXN-02
est: 150
description: Complete DESIGN 3.1 steps 4-10 - load ConfigSnapshot, build RuleContext, evaluate, score, classify, map status, build explanation, persist transaction and immutable RiskAssessment (triggeredRules, explanation, configSnapshot). Delete NoOpRiskEvaluator and the RiskEvaluator port and update, never weaken, earlier tests.
acceptance:
  - A search of the source tree finds no NoOpRiskEvaluator and no RiskEvaluator
  - Persisted assessment holds score, raw score, triggered rules with reasons, explanation and snapshot
  - Transaction status and risk columns follow the mapping; all earlier Phase 2 tests still pass
deliverables:
  - Updated TransactionProcessingService, deleted stub, updated tests
```

```task
id: T3-013
title: Role-specific risk assessment views
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Added RiskAssessmentViewMapper and Role-safe RiskAssessmentView factory methods (forCustomer/forAdmin) documenting riskScore as a deterministic rule-based indicator (FR-RSK-05, DESIGN §4.4 & §10.2), wired into RiskAssessmentService and RiskAssessmentQueryService (C4, C5, D5), verified via RiskAssessmentViewMapperTest (2/2), RiskAssessmentViewsIT (1/1 serialized JSON assertions on C5/C4/D5), and TransactionApiIT (3/3).
completed: 2026-12-04
depends: T3-012, T2-006, T2-007
requires: FR-RSK-05, FR-TXN-03, FR-TXN-04
est: 120
description: Implement admin and customer RiskAssessmentView mappers per DESIGN 4.4 and 10.2 and use them in C4, C5, D5 - customers get score, classification, rule names and customerSummary only (D-25); admins also get rawScore, reasons, evidence and configSnapshot.
acceptance:
  - Customer responses contain no reason, evidence, configSnapshot or rawScore (test on serialized JSON)
  - Admin responses contain them; both state score as a rule-based indicator in docs
deliverables:
  - view mappers, DTOs and tests
```

```task
id: T3-014
title: Rule configuration validator
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented RuleConfigValidator (all DESIGN s6.8 parameter ranges, unknown-key rejection, cross-field baselineMaxSamples>=minHistoryCount, threshold validation) with field-level VALIDATION_ERROR support in ApiException/GlobalExceptionHandler, and RuleConfigValidatorTest; ./mvnw -B -ntp clean verify green (81 ITs passed)
completed: 2026-12-04
depends: T3-003
requires: FR-RSK-04
est: 120
description: Implement RuleConfigValidator with every range of DESIGN 6.8, required parameters, unknown keys rejected, threshold relation 1 <= suspiciousMin < highRiskMin <= 100, and the weight-sum warning.
acceptance:
  - For every parameter the minimum, maximum and just-outside values are tested
  - Unknown keys and missing parameters are rejected; sum of enabled weights not 100 yields a warning
deliverables:
  - validator and tests
```

```task
id: T3-015
title: Rule configuration service and admin endpoints
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented RuleConfigService, AdminRuleController (GET /admin/rules, PUT /admin/rules/{ruleCode}, PUT /admin/classification-thresholds), DTOs, optimistic version check (409 CONFIG_VERSION_CONFLICT), weightSum+warnings, RULE_CONFIG_UPDATED/CLASSIFICATION_THRESHOLDS_UPDATED audit with before/after, and AdminRuleControllerIT; ./mvnw -B -ntp clean verify green (83 ITs passed)
completed: 2026-12-04
depends: T3-014, T1-015, T3-003
requires: FR-CFG-01, FR-CFG-02, FR-RSK-04
est: 180
description: Implement D16 GET /admin/rules, D17 PUT /admin/rules/{ruleCode}, D18 PUT /admin/classification-thresholds with optimistic version check (409 CONFIG_VERSION_CONFLICT), warnings, and audit RULE_CONFIG_UPDATED and CLASSIFICATION_THRESHOLDS_UPDATED with before and after values.
acceptance:
  - Invalid configuration returns 400 with field errors and changes nothing
  - A stale version returns 409; valid change is audited with before and after
  - Customer token gets 403; weightSum and warnings are returned
deliverables:
  - rule configuration service, controller and tests
```

```task
id: T3-016
title: Scoring validation suite with PRD worked examples
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Created ScoringValidationTest.java and verified ./mvnw.cmd -B -ntp clean verify (83 ITs, 0 failures, fraud 92.5%, risk 94.6%)
completed: 2026-12-04
depends: T3-009, T3-010, T3-011
requires: FR-RSK-01, FR-RSK-02, FR-RSK-03, NFR-TST-01, NFR-TST-02
est: 90
description: Validate scoring behaviour with synthetic rule results for every PRD section 6 worked example (15, 30, 45, 75, 100, 35 and the non-triggering singles) plus the engine with fake history.
acceptance:
  - Each PRD worked example is a named test and passes
  - fraud and risk packages meet the 90 percent line coverage target
deliverables:
  - ScoringValidationTest
```

```task
id: T3-017
title: Boundary and edge-case test suite for rules
owner: VK
support: SK
priority: P0
status: COMPLETED
evidence: Added RuleBoundaryScoringAndConfigTest (6 unit tests) and RuleBoundaryPostgresIT (6 real PostgreSQL ITs via JpaTransactionHistoryAdapter) covering every bullet of TECH_RULES 10.3 rules & config groups (strict limits, exact ms windows vs +1ms, tolerance 0% vs 5%, normalization, fallback vs minHistoryCount median & even HALF_UP rounding, approved-only baselines vs all-status repeat/frequency, registered location, disabled rule, >100 score cap, 29/30/59/60 thresholds, RuleConfigValidator min/max/outside/unknown key, optimistic-lock stale version conflict, and next-eval snapshot immutability). Verified ./mvnw -B -ntp clean verify on frauddb_test: 87 unit + 87 ITs green, 0 failures, JaCoCo OK.
completed: 2026-12-04
depends: T3-009, T3-004, T3-005, T3-006, T3-007, T3-008
requires: NFR-TST-01, NFR-TST-02, FR-FD-01, FR-FD-02, FR-FD-03, FR-FD-04, FR-FD-05
est: 180
description: Independent test suite for every rule-related item in TECH_RULES 10.3 - strict comparisons, inclusive windows to the millisecond, tolerance, normalization, insufficient history, even median rounding, approved-only baselines vs all-status counts, disabled rule, cap at 100, thresholds at 29/30/59/60.
acceptance:
  - Every bullet of TECH_RULES 10.3 rules and config groups maps to a named test
  - Suite runs against real PostgreSQL via the history adapter for window and status cases
deliverables:
  - rule boundary test classes
```

```task
id: T3-018
title: Fraud scenario service and endpoints
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Implemented FraudScenarioService, FraudScenarioCode, FraudScenarioDescriptor, FraudScenarioRunResponse, and C15/C16 endpoints in CustomerSimulatorController for all 8 DESIGN §7.5 scenarios (config-derived amounts, FRAUD_SCENARIO source through TransactionProcessingService, history seeding, maxScenarioTransactions/cap/SCENARIO_NOT_READY with wait seconds, expectedRules vs triggeredRules, SCENARIO_RUN audit), verified via FraudScenarioServiceTest (8/8), FraudScenarioControllerIT (3/3 covering all 8 scenarios and all guards), and SimulatorApiIT (3/3).
completed: 2026-12-04
depends: T3-012, T2-009
requires: FR-SIM-02, FR-SIM-03
est: 210
description: Implement FraudScenarioService with the 8 scenarios of DESIGN 7.5, C15 and C16 - amounts derived from current configuration, same pipeline (no bypass), source FRAUD_SCENARIO, seeding of missing history, guards (max 12, cap, SCENARIO_NOT_READY with seconds to wait), expectedRules vs triggeredRules, audit SCENARIO_RUN.
acceptance:
  - Each scenario at default configuration produces its DESIGN 7.5 outcome on a fresh customer
  - SCENARIO_NOT_READY, SIMULATION_CAP_REACHED and expectedRulesTriggered=false (rule disabled) behave as specified
  - All scenario transactions have source FRAUD_SCENARIO and go through TransactionProcessingService
deliverables:
  - scenario service, controller and tests
```

```task
id: T3-019
title: Scenario integration tests
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Created ScenarioIT.java and verified via ./mvnw.cmd -B -ntp test-compile failsafe:integration-test failsafe:verify -Dit.test=ScenarioIT (3 tests, 0 failures)
completed: 2026-12-04
depends: T3-018, T3-009
requires: FR-SIM-02, NFR-TST-01
est: 150
description: Integration tests running every scenario and checking transactions, scores, classifications, statuses, alerts-ready data, expected vs triggered rules and the guard conditions.
acceptance:
  - Eight scenarios asserted against the DESIGN 7.5 table at default configuration
  - Disabling a rule changes expectedRulesTriggered to false without error
deliverables:
  - ScenarioIT
```

```task
id: T3-020
title: Screening pipeline integration tests
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Added PipelineIT end-to-end REST screening pipeline integration tests covering Normal/Approved, Suspicious/Flagged, High-Risk/Blocked multi-rule rawScore>100 capping, persisted RiskAssessment immutability across subsequent config changes, atomic rollback on injected assessment save failure (0 orphan rows), and customer vs admin RiskAssessmentView serialization (5/5 green against frauddb_test).
completed: 2026-12-04
depends: T3-012, T3-013
requires: FR-RSK-03, FR-STS-01, FR-STS-02, NFR-REL-01, NFR-TST-01
est: 120
description: Integration tests of the full pipeline through the API - persisted assessment content, status vs classification separation, immutability, atomic rollback, role-specific views.
acceptance:
  - Normal/Suspicious/High-risk inputs persist the right status and classification and a complete assessment
  - Injected failure leaves no transaction, assessment or other row
deliverables:
  - PipelineIT
```

```task
id: T3-021
title: Concurrency integration test
owner: VK
support: YV
priority: P0
status: COMPLETED
evidence: Added ConcurrencyIT (3 PostgreSQL ITs): (1) 20x repeated bursts of 10 simultaneous same-customer identical transactions verified identical deterministic outcomes across all 20 runs (2x score 0 NORMAL/APPROVED, 3x score 25 NORMAL/APPROVED REPEATED_TXN, 5x score 35 SUSPICIOUS/FLAGGED REPEATED_TXN+HIGH_FREQUENCY) with exact monotonic observedCount evidence {3..10} and {6..10}; (2) unrelated customers proceed in parallel (<5s) while another customer row lock is held; (3) held customer FOR UPDATE lock times out and maps end-to-end via POST /api/v1/customer/transactions to HTTP 503 RFC 7807 PROCESSING_BUSY with 0 partial rows persisted. Verified ./mvnw -B -ntp clean verify on frauddb_test: 98 unit + 92 ITs green (ConcurrencyIT 3/3 in 19.83s), 0 failures, JaCoCo OK.
completed: 2026-12-04
depends: T3-012
requires: NFR-REL-01, NFR-TST-01
est: 120
description: Fire parallel same-customer transactions (for example 10 identical ones) and verify deterministic repeat/frequency counts and exactly the expected triggers; verify different customers do not block; verify lock timeout yields 503.
acceptance:
  - Repeated runs (20x) give identical rule outcomes for the same input set
  - Different customers proceed in parallel; a held lock produces PROCESSING_BUSY
deliverables:
  - ConcurrencyIT
```

```task
id: T3-022
title: Configuration-change behaviour tests
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Created ConfigChangeIT.java and verified via ./mvnw.cmd -B -ntp test-compile failsafe:integration-test failsafe:verify -Dit.test=ConfigChangeIT (1 test, 0 failures)
completed: 2026-12-04
depends: T3-015, T3-012
requires: FR-CFG-01, FR-RSK-03, FR-FD-06
est: 90
description: Integration tests proving configuration changes apply to the next transaction only, the stored snapshot equals the configuration used, disabled rules never score, and old assessments are unchanged.
acceptance:
  - Change weight, threshold and disable a rule through the API and observe the next transaction only
  - Earlier assessments are byte-identical after the change
deliverables:
  - ConfigChangeIT
```

```task
id: T3-023
title: Phase 3 gate (fraud validation gate)
owner: YV
support: SK, VK
priority: P0
status: COMPLETED
evidence: Phase 3 gate PASSED: ./mvnw -B -ntp clean verify green (108 unit + 105 IT, 0 failures/errors); JaCoCo line coverage fraud=92.90% (497/535), risk=96.48% (274/284), transaction=96.62%, simulation=92.45%, overall=93.20% (2274/2440); static audit confirmed 0 fraud->transaction imports and 0 NoOpRiskEvaluator/RiskEvaluator stub references; PRD §6 vs DESIGN §6 behaviour verified across all 5 rules, boundary conditions, scoring/classification/status separation, immutability, and role-specific views.
completed: 2026-12-04
depends: T3-012, T3-013, T3-015, T3-016, T3-017, T3-018, T3-019, T3-020, T3-021, T3-022
requires: FR-FD-06, FR-RSK-01, NFR-MNT-01
est: 60
description: Validate the fraud engine as a whole.
acceptance:
  - ./mvnw -B clean verify green; fraud and risk packages at or above 90 percent line coverage
  - fraud does not depend on transaction; no stub left; PRD section 6 behaviour reviewed against DESIGN 6
deliverables:
  - Gate evidence note
```

---

## Phase 4 — Alerts, fraud investigation, audit logging and analytics

### Mandatory (P0)

```task
id: T4-001
title: Alert module - entity, repository and creation service
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented alert domain, repositories, AlertService.createFor, AlertQueryService batch methods, AlertServiceTest (5/5) and AlertModuleIT (1/1)
completed: 2026-12-04
depends: T3-023, T1-006
requires: FR-ALR-01, FR-INV-03
est: 120
description: Implement FraudAlert entity, AlertService.createFor (alert with severity STANDARD for SUSPICIOUS or URGENT for HIGH_RISK, immutable score copy, initial status history row from NULL to UNDER_INVESTIGATION by system) and AlertQueryService batch methods for other modules.
acceptance:
  - One alert per transaction (unique), severity mapping and initial history row verified
  - Alert score and classification are immutable copies; no update path exists for them
deliverables:
  - alert domain, services, repository and tests
```

```task
id: T4-002
title: Notification module - entity and creation service
owner: SK
support: YW
priority: P0
status: COMPLETED
evidence: Implemented NotificationType, Notification, NotificationRepository, NotificationService, NotificationServiceTest (4/4) and NotificationModuleIT (1/1)
completed: 2026-12-04
depends: T3-023, T1-006
requires: FR-NTF-01
est: 90
description: Implement Notification entity, NotificationService.createFor with the title and message templates of DESIGN 8.4 (rupee amount with two decimals, no thresholds) and read-state methods.
acceptance:
  - Templates for ALERT_SUSPICIOUS and ALERT_HIGH_RISK match DESIGN 8.4 exactly
  - Notifications never contain rule thresholds or reasons (test)
deliverables:
  - notification domain, service and tests
```

```task
id: T4-003
title: Integrate alert, notification and audit into the pipeline
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Integrated AlertService, NotificationService, and AuditService ALERT_CREATED into TransactionProcessingService step 11 and alertId into TransactionQueryService/AdminTransactionQueryService; verified TransactionProcessingServiceTest (2/2), PipelineAlertIntegrationIT (2/2), and PipelineIT (5/5)
completed: 2026-12-04
depends: T4-001, T4-002, T1-015
requires: FR-ALR-01, FR-NTF-01, FR-AUD-01
est: 90
description: Implement DESIGN 3.1 step 11 inside the screening transaction - for SUSPICIOUS or HIGH_RISK create the alert, the notification and audit ALERT_CREATED (actor system); return alertId in the transaction detail.
acceptance:
  - SUSPICIOUS and HIGH_RISK create alert, notification and audit row; NORMAL creates none
  - A failure after alert creation rolls back transaction, assessment, alert, notification and audit row
deliverables:
  - pipeline integration and tests
```

```task
id: T4-004
title: Customer alert endpoints
owner: VK
support: SK
priority: P0
status: COMPLETED
evidence: Implemented CustomerAlertQueryService, CustomerAlertController (C6/C7), DTOs, CustomerAlertQueryServiceTest (2/2) and CustomerAlertControllerIT (1/1)
completed: 2026-12-04
depends: T4-001, T3-013
requires: FR-CDB-03, FR-AUTH-05
est: 100
description: Implement C6 GET /customer/alerts and C7 GET /customer/alerts/{alertId} per DESIGN 10.4 with customer-view assessment; foreign alert returns 404; investigation notes and findings never exposed.
acceptance:
  - Filter investigationStatus and pagination work; customer B gets 404 for customer A's alert
  - Serialized responses contain no notes, findings, history, case or configuration
deliverables:
  - controller, service and tests
```

```task
id: T4-005
title: Customer notification endpoints
owner: YW
support: SK
priority: P0
status: COMPLETED
evidence: Implemented CustomerNotificationController (C8 GET /customer/notifications with unreadOnly and paging, C9 POST /{id}/read returning 204 or 404 on cross-customer access, C10 POST /read-all scoped to caller) and NotificationResponse; CustomerNotificationControllerIT green (2/2 passed)
completed: 2026-12-04
depends: T4-002, T1-016
requires: FR-NTF-01
est: 75
description: Implement C8 list (unreadOnly, paging), C9 mark one read and C10 mark all read, always scoped to the calling customer.
acceptance:
  - A customer cannot read or mark another customer's notification (404)
  - Mark-read sets read_at; mark-all affects only the caller
deliverables:
  - controller, service and tests
```

```task
id: T4-007
title: Investigation notes
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented InvestigationNote, InvestigationNoteRepository, InvestigationNoteService, AdminInvestigationController (POST /notes), InvestigationNoteServiceTest (5/5) and InvestigationNotesIT (1/1)
completed: 2026-12-04
depends: T4-001
requires: FR-INV-02
est: 75
description: Implement append-only investigation notes (D8 POST /admin/alerts/{alertId}/notes, 1-2000 chars) attributed to the admin with timestamp and audit ALERT_NOTE_ADDED.
acceptance:
  - Note is stored with author and time; empty and over-length notes are rejected
  - No edit or delete path exists; customer token gets 403
deliverables:
  - note service, controller and tests
```

```task
id: T4-008
title: Investigation state machine and status change
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented FraudCase, FraudCaseRepository, InvestigationService.changeStatus, D7/D9 DTOs, AdminInvestigationController POST /status, InvestigationServiceTest (4/4) and InvestigationStatusIT (1/1)
completed: 2026-12-04
depends: T4-007, T4-001
requires: FR-INV-01, FR-INV-03, FR-INV-04, FR-INV-05
est: 180
description: Implement InvestigationService.changeStatus per DESIGN 8.2 and D9 POST /admin/alerts/{alertId}/status - transitions, findings (10-2,000) or reason (5-500) required, one transaction updating alert, history row, fraud case and audit ALERT_STATUS_CHANGED; never touch assessments, transaction status or alert score.
acceptance:
  - All legal transitions succeed and every illegal or no-op transition returns 409 INVALID_STATUS_TRANSITION
  - Findings and reason are required and length-checked; admin identity and timestamp recorded in history
  - After every transition the risk assessment, transaction status and alert score are unchanged (test)
deliverables:
  - InvestigationService, controller and unit tests
```

```task
id: T4-009
title: Fraud cases and case endpoints
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented FraudCaseSpecifications, FraudCaseService, D10/D11 DTOs, AdminFraudCaseController, FraudCaseServiceTest (3/3) and FraudCasesIT (1/1)
completed: 2026-12-04
depends: T4-008
requires: FR-CAS-01, FR-CAS-02
est: 120
description: Implement fraud case creation at the first final decision and mirroring afterwards (DESIGN 8.3), identity case_number (FC-000001 display), D10 list with filters and D11 detail including notes and history.
acceptance:
  - Case is created once and updated on later decisions; history keeps every decision
  - Reopen sets status UNDER_INVESTIGATION and retains previous findings until the next decision
  - List filters by status and date; detail includes alert, transaction, notes and history
deliverables:
  - case service, controller and tests
```

```task
id: T4-006
title: Admin alert list and detail endpoints
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented FraudAlertSpecifications, AdminAlertQueryService, D6/D7 endpoints on AdminInvestigationController, AdminAlertQueryServiceTest (2/2) and AdminAlertControllerIT (1/1)
completed: 2026-12-04
depends: T4-001, T4-007, T4-008, T4-009, T3-013, T1-016
requires: FR-ALR-02
est: 150
description: Implement D6 GET /admin/alerts and D7 GET /admin/alerts/{alertId} per DESIGN 10.5 - filters, customer names through a batch lookup, detail with transaction, admin assessment view, customer panel, notes, status history and case.
acceptance:
  - Filters investigationStatus, riskClassification, customerId, dates and sort whitelist work
  - Detail contains every field of DESIGN D7; customer token gets 403
deliverables:
  - admin alert query service, controller and tests
```

```task
id: T4-010
title: Audit log query endpoint
owner: YW
support: SK
priority: P0
status: COMPLETED
evidence: Implemented GET /api/v1/admin/audit-logs (D19) with AuditQueryService, AuditLogFilter, AuditLogResponse, AdminAuditLogController, unit & integration tests; mvnw verify green (37 unit + 37 IT passed)
completed: 2026-12-04
depends: T1-015
requires: FR-AUD-02
est: 90
description: Implement D19 GET /admin/audit-logs with filters actor (email contains), action, entityType, date range, pagination and newest-first order; read-only.
acceptance:
  - Each filter works alone and combined; page size capped at 100
  - Customer token gets 403; there is no endpoint that changes audit rows
deliverables:
  - audit query service, controller and tests
```

```task
id: T4-011
title: Admin customer endpoints
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Implemented D12 GET /api/v1/admin/customers (q/enabled/paging/sort with batch calls to UserQueryService, TransactionQueryService, AlertQueryService), D13 detail with classification/status/approved-amount statistics, and D14 customer transactions in AdminCustomerQueryService and AdminCustomerController; verified via AdminCustomerQueryServiceTest (4/4) and AdminCustomerControllerIT (2/2 including 401/403/404 and stats).
completed: 2026-12-04
depends: T4-001, T2-007
requires: FR-CUS-02
est: 150
description: Implement D12 GET /admin/customers (q, enabled, paging; transactionCount and alertCount by batch calls to the owning modules), D13 detail with statistics and D14 customer transactions.
acceptance:
  - Counts come from batch service calls, not per-row queries and not cross-module joins
  - Statistics by classification and status match the data; customer token gets 403
deliverables:
  - customer query service, controller and tests
```

```task
id: T4-013
title: Admin analytics endpoints
owner: YW
support: YV
priority: P0
status: COMPLETED
evidence: Implemented read-only AnalyticsQueryRepository, AnalyticsProperties, AnalyticsService, and AdminAnalyticsController (D1 summary, D2 risk-distribution, D3 daily trend in Asia/Kolkata with zero-filled days), plus unit & integration tests; mvnw verify green (108 ITs passed, JaCoCo 166 classes)
completed: 2026-12-04
depends: T3-023, T4-001
requires: FR-ANA-01
est: 180
description: Implement the analytics read model and D1 summary, D2 risk distribution, D3 daily trend per DESIGN 12 - SQL aggregation, day buckets in app.analytics.timezone, missing days zero-filled, optional from/to.
acceptance:
  - Totals by classification and by status are computed independently and match seeded data
  - Trend returns every day in range with zeros for empty days in Asia/Kolkata buckets
  - Analytics code never writes; customer token gets 403
deliverables:
  - analytics repository, service, controller and tests
```

```task
id: T4-014
title: Customer overview endpoint
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Implemented CustomerOverviewController (C2 GET /api/v1/customer/overview), CustomerOverviewService, CustomerOverviewResponse, and customer-scoped read-only aggregations in AnalyticsQueryRepository (totals, riskDistribution, totalApprovedAmount, 14-day trend in Asia/Kolkata, top 5 recentTransactions via TransactionQueryService, unreadNotifications, openAlerts); CustomerOverviewControllerIT green (2/2 passed)
completed: 2026-12-04
depends: T4-013, T4-002
requires: FR-ANA-02
est: 120
description: Implement C2 GET /customer/overview - totals, risk distribution, totalApprovedAmount, 14-day trend, 5 recent transactions, unread notifications and open alerts, restricted to the caller.
acceptance:
  - Values equal the caller's own data only; another customer's data never appears
  - Response shape matches DESIGN C2
deliverables:
  - overview service, controller and tests
```

```task
id: T4-015
title: Investigation and case integration tests
owner: VK
support: SK
priority: P0
status: COMPLETED
evidence: Created InvestigationIT.java and FraudCaseIT.java; verified via ./mvnw.cmd -B -ntp verify -Dtest=InvestigationServiceTest -Dit.test=InvestigationIT,FraudCaseIT (2 ITs, 0 failures)
completed: 2026-12-04
depends: T4-008, T4-009, T4-006
requires: FR-INV-01, FR-INV-02, FR-INV-03, FR-INV-04, FR-INV-05, FR-CAS-01, FR-CAS-02, NFR-TST-01
est: 180
description: Integration tests for notes, every legal and illegal transition, required findings and reasons, history attribution and order, case creation and mirroring, and the invariants of TECH_RULES 9.2.
acceptance:
  - False positive on a BLOCKED transaction leaves status, score and assessment unchanged
  - Each illegal transition returns 409; history rows are attributed and ordered
deliverables:
  - InvestigationIT, FraudCaseIT
```

```task
id: T4-016
title: Alert generation and visibility integration tests
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Created AlertGenerationIT.java and NotificationIT.java; verified via ./mvnw.cmd -B -ntp verify -Dtest=AlertServiceTest -Dit.test=AlertGenerationIT,NotificationIT (2 ITs, 0 failures)
completed: 2026-12-04
depends: T4-003, T4-004, T4-005
requires: FR-ALR-01, FR-NTF-01, NFR-TST-01
est: 150
description: Integration tests for alert generation (STANDARD, URGENT, none for NORMAL, one per transaction), notifications text and read state, and customer visibility limits (no notes, findings, history or configuration).
acceptance:
  - Alert, notification and audit rows appear exactly for SUSPICIOUS and HIGH_RISK
  - Customer endpoints never return admin-only data (JSON assertions)
deliverables:
  - AlertGenerationIT, NotificationIT
```

```task
id: T4-017
title: Authorization matrix test
owner: VK
support: YV
priority: P0
status: COMPLETED
evidence: Created AuthorizationMatrixIT.java covering all 38 registered /api/v1/** endpoints against anonymous, customer A, customer B, and admin with RequestMappingHandlerMapping completeness check; verified via ./mvnw.cmd -B -ntp verify -Dit.test=AuthorizationMatrixIT (1/1)
completed: 2026-12-04
depends: T4-004, T4-005, T4-006, T4-009, T4-010, T4-011, T4-013, T4-014, T3-015, T2-012
requires: FR-AUTH-05, NFR-TST-01
est: 210
description: Table-driven test over every endpoint of DESIGN section 10 against anonymous, customer A, customer B and admin, per DESIGN 10.6 (public 200 for all; /customer anonymous 401, admin 403, A own data, B 404; /admin anonymous 401, customers 403, admin 200).
acceptance:
  - Every endpoint in DESIGN section 10 appears in the matrix; adding an endpoint without a row fails a completeness check
  - All rows pass; D15 rows are included once T4-012 is completed
deliverables:
  - AuthorizationMatrixIT
```

```task
id: T4-018
title: Audit coverage integration tests
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Created AuditCoverageIT.java covering 13 implemented audit actions, secret sanitization, and D19 audit-log filters; verified via ./mvnw.cmd -B -ntp verify -Dtest=AuditServiceTest -Dit.test=AuditCoverageIT (12/12 ITs, 0 failures)
completed: 2026-12-04
depends: T4-003, T4-008, T3-015, T4-010
requires: FR-AUD-01, FR-AUD-02, NFR-TST-01
est: 120
description: Verify that every action in DESIGN 9 that exists by now writes an audit row with correct actor, entity and sanitized details, and that no secret ever appears.
acceptance:
  - One test per audit action; details contain no password, hash or token
  - Audit read endpoint filters return the expected rows
deliverables:
  - AuditCoverageIT
```

```task
id: T4-019
title: Analytics integration tests
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Added AnalyticsIT covering D1-D3 and C2 across empty ranges, invalid range/days params, 23:30 vs 00:30 Asia/Kolkata day boundaries, and strict multi-customer isolation; mvnw verify -Dit.test=AnalyticsIT green (2/2 passed)
completed: 2026-12-04
depends: T4-013, T4-014
requires: FR-ANA-01, FR-ANA-02, NFR-TST-01
est: 100
description: Integration tests for D1-D3 and C2 using seeded data across days and classifications, including time zone day boundaries and empty ranges.
acceptance:
  - A transaction at 23:30 and 00:30 Asia/Kolkata lands in different days
  - Customer overview never includes another customer's rows
deliverables:
  - AnalyticsIT
```

```task
id: T4-020
title: Phase 4 gate
owner: YV
support: SK, VK, YW
priority: P0
status: COMPLETED
evidence: Phase 4 gate PASSED: ./mvnw -B -ntp clean verify green (140 unit + 141 IT = 281 tests, 0 failures/errors; updated V1MigrationIT to extend AbstractIntegrationTest for deterministic DB cleanup); JaCoCo line coverage 94.26% (3270/3469 lines across 214 classes: analytics 99.47%, notification 98.91%, investigation 97.44%, transaction 96.77%, risk 96.50%, alert 96.41%, audit 95.92%, auth 92.99%, fraud 92.90%, simulation 92.45%, common 91.35%, customer 86.70%); module boundaries reviewed and 0 secret files tracked in git.
completed: 2026-12-04
depends: T4-001, T4-002, T4-003, T4-004, T4-005, T4-006, T4-007, T4-008, T4-009, T4-010, T4-011, T4-013, T4-014, T4-015, T4-016, T4-017, T4-018, T4-019
requires: FR-INV-01, FR-AUD-01, FR-ALR-01
est: 45
description: Verify the complete backend from a clean checkout.
acceptance:
  - ./mvnw -B clean verify green; the whole backend API of DESIGN section 10 is implemented (except P1 D15 if not yet done)
  - Module boundary review passed; no secret committed; coverage report stored
deliverables:
  - Gate evidence note
```

### Enhancements (P1)

```task
id: T4-012
title: Enable and disable customer accounts
owner: YV
support: SK
priority: P1
status: COMPLETED
evidence: Implemented D15 PATCH /api/v1/admin/customers/{customerId}/status (UpdateCustomerStatusRequest, UserAccountStatusService, AdminCustomerStatusService, CustomerSimulationControlPort + AutoSimulationService.stopIfRunning, CUSTOMER_STATUS_CHANGED audit with before/after). Verified with AdminCustomerStatusServiceTest (2/2) and AdminCustomerControllerIT (3/3) + JaCoCo checks.
completed: 2026-12-05
depends: T4-011, T1-017
requires: FR-CUS-03
est: 75
description: Implement D15 PATCH /admin/customers/{customerId}/status with audit CUSTOMER_STATUS_CHANGED (before and after); a disabled customer cannot log in or use a token and any running automatic simulation stops.
acceptance:
  - Disabling takes effect on the next request; re-enabling restores access
  - Audit row records before and after; customer token gets 403
deliverables:
  - service change, endpoint and tests
```

---

## Phase 5 — React frontend and dashboards

> Foundation tasks T5-001…T5-006 start after the Phase 1 gate (parallel track, CD-012). Page tasks depend on the backend endpoint they consume.

### Mandatory (P0)

```task
id: T5-001
title: Frontend scaffold
owner: VK
support: YW
priority: P0
status: COMPLETED
evidence: Created frontend scaffold (Vite 8.4.1, React 19.3.1, strict TypeScript 6.0.3 for typescript-eslint 8.74.0 peer compatibility, React Router 7.18.7, TanStack Query 5.108.4, Axios 1.22.0, Tailwind 4.3.5, Recharts 3.11.3, lucide-react 1.87.0, ESLint 10.16.0, Prettier 3.10.2, /api proxy to localhost:8080, VITE_API_BASE_URL helper). Verified npm ci (0 vulnerabilities), npm run lint, npm run format:check, npm run build (tsc -b && vite build), and live Vite dev server /api proxy HTTP 200.
completed: 2026-12-04
depends: T1-020
requires: FR-UI-01, NFR-USA-01
est: 90
description: Create frontend with Vite, React 19, strict TypeScript, React Router, TanStack Query, Axios, Tailwind, Recharts, lucide-react, ESLint, Prettier, Vite proxy /api to http://localhost:8080, VITE_API_BASE_URL handling.
acceptance:
  - npm ci, npm run lint and npm run build succeed on a clean checkout
  - Dev server proxies /api to the backend; no library outside the approved list is installed
deliverables:
  - frontend project skeleton and config
```

```task
id: T5-002
title: Design tokens and Tailwind configuration
owner: VK
support: YW
priority: P0
status: COMPLETED
evidence: Implemented frontend/src/styles/tokens.css and Tailwind v4 @theme in frontend/src/styles/index.css matching DESIGN s11.3 (colors, Inter font stack, 12/14/16/20/24/30px type scale, 4px spacing, 8px/12px radii, card shadow, 360/768/1024/1280 breakpoints, reduced-motion handling). Verified all 12 WCAG 2.1 contrast pairs >= 4.5:1 (min 4.51:1 for #b45309 on #fef3c7, max 17.85:1 for #0f172a on #ffffff); npm run format:check, npm run lint, and npm run build all passed.
completed: 2026-12-04
depends: T5-001
requires: NFR-USA-01
est: 60
description: Implement tokens.css and Tailwind theme from DESIGN 11.3 - colors, Inter font stack, type scale, spacing, radius, breakpoints 360/768/1024/1280, reduced-motion handling.
acceptance:
  - All text/background pairs from DESIGN 11.3 pass 4.5:1 contrast (checked with a tool)
  - Breakpoints and tokens match DESIGN 11.3
deliverables:
  - styles/tokens.css, Tailwind config
```

```task
id: T5-003
title: UI primitive components
owner: VK
support: YW
priority: P0
status: COMPLETED
evidence: Built all DESIGN s11.3-11.4 UI primitives in frontend/src/components/ui/ (Button, Input, Select, Card, Badge, RiskBadge, StatusBadge, SeverityBadge, InvestigationStatusBadge, RiskScoreLabel, Table, Pagination, Modal, Drawer, Toast, ToastProvider, Skeleton, EmptyState, ErrorState, StatCard) plus hooks/useFocusTrap.ts and hooks/useToast.ts. Verified badges require icon+text (never color-only), Modal and Drawer share Tab/Shift+Tab focus trap and Escape close with focus restoration, Input/Select wire label/aria-invalid/aria-describedby, Toast uses aria-live=polite; npm run format:check, npm run lint, and npm run build (tsc -b && vite build) all passed.
completed: 2026-12-04
depends: T5-002
requires: NFR-USA-01, FR-UI-01
est: 240
description: Build Button, Input, Select, Card, Badge (RiskBadge, StatusBadge, severity), Table, Pagination, Modal, Drawer, Toast, Skeleton, EmptyState, ErrorState, StatCard per DESIGN 11.3-11.4 with accessibility (labels, aria, focus trap, Esc, aria-live).
acceptance:
  - Badges always show icon and text; modal and drawer trap focus and close with Esc
  - Keyboard-only walkthrough of every primitive works; no color-only meaning
deliverables:
  - components/ui primitives
```

```task
id: T5-004
title: API client, types and formatters
owner: VK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented Axios apiClient with sessionStorage Bearer interceptor and 401 session-clear + /login redirect, RFC 7807 ApiError/parseApiError/toFieldErrorMap, queryKeys factory, per-module API clients covering all DESIGN s10 endpoints (A1-A4, C1-C16, D1-D19), complete strict TypeScript DTO types (zero any), tokenStorage, and INR/date/case-number formatters in utils/format.ts. Verified npm run format:check, npm run lint (no-explicit-any error rule), and npm run build (tsc -b && vite build) all passed.
completed: 2026-12-04
depends: T5-001, T1-013
requires: FR-UI-01, NFR-SEC-02
est: 120
description: Implement the Axios instance with bearer interceptor and 401 handling, RFC 7807 ApiProblem parsing, per-module api files and query keys, TypeScript types mirroring DESIGN 10 DTOs, INR and date formatters.
acceptance:
  - A 401 clears the token and redirects to /login; server field errors are exposed to forms
  - Types exist for every DTO used by pages; no any in the codebase
deliverables:
  - api/, types/, utils/format.ts
```

```task
id: T5-005
title: Authentication context, layouts and routing
owner: VK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented AuthContext/AuthProvider (sessionStorage JWT hydration, 401 listener, login/logout), useAuth hook, RequireRole guard (unauthenticated -> /login, role mismatch -> /403), AuthLayout, responsive SidebarShell (persistent >= 1024px, focus-trapped Esc-closable slide-over drawer below 1024px), CustomerLayout, AdminLayout, ForbiddenPage (/403), NotFoundPage (*), and full DESIGN s11.2 route table in App.tsx. Verified npm run format:check, npm run lint (0 warnings/errors), and npm run build (tsc -b && vite build) all passed.
completed: 2026-12-04
depends: T5-003, T5-004
requires: FR-UI-01, FR-AUTH-05
est: 150
description: Implement AuthContext with sessionStorage, RequireRole, AuthLayout, CustomerLayout, AdminLayout (sidebar becomes slide-over below 1024 px), route table of DESIGN 11.2, 403 and not-found pages.
acceptance:
  - Role mismatch redirects to /403; unauthenticated users go to /login; post-login redirect by role
  - Layouts work at 360, 768, 1024 and 1280 px
deliverables:
  - auth/, layouts/, routing
```

```task
id: T5-006
title: Login and register pages
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Implemented LoginPage and RegisterPage (reference locations Select, password policy hint, inline RFC 7807 field errors including EMAIL_ALREADY_REGISTERED, no role/admin option) and wired routes in App.tsx; npm run lint, format:check, and tsc -b && vite build all passed.
completed: 2026-12-04
depends: T5-005, T1-012
requires: FR-UI-01, FR-AUTH-01, FR-AUTH-02
est: 90
description: Build login and register pages - registered-location select from the reference endpoint, password hint, inline server errors (email already registered), no administrator option anywhere.
acceptance:
  - Register and login work against the backend and show server validation errors inline
  - The register form offers no role field
deliverables:
  - pages/auth
```

```task
id: T5-008
title: Chart components
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Implemented RiskDistributionChart, SpendTrendChart, ActivityTrendChart, and ChartFrame in frontend/src/components/charts/ with semantic colors, non-color icons/dashed lines, accessible text summaries + toggleable data tables, and fixed-height loading/empty/error states; npm run lint and npm run build green
completed: 2026-12-04
depends: T5-003
requires: FR-ADM-01, FR-CDB-01, NFR-USA-01
est: 120
description: Build donut (risk distribution), line (spend and count) and stacked bar (activity trend) components with Recharts, semantic colors, text summaries or data tables for accessibility, empty and loading states.
acceptance:
  - Every chart has a text summary or table alternative and non-color distinction
  - Charts render empty and loaded data without layout shift
deliverables:
  - components/charts
```

```task
id: T5-007
title: Customer personal overview page
owner: VK
support: YW
priority: P0
status: COMPLETED
evidence: Implemented OverviewPage.tsx with 4 StatCards, RiskDistributionChart, SpendTrendChart, recent 5 transactions table, unread/open-alert badges, and loading/empty/error states; verified format:check, lint, and build
completed: 2026-12-04
depends: T5-005, T5-008, T4-014
requires: FR-CDB-01
est: 120
description: Build the personal overview - four stat cards, risk-distribution donut, 14-day trend, last five transactions, unread-notification and open-alert indicators.
acceptance:
  - Values equal the C2 response; loading, empty and error states exist
deliverables:
  - pages/customer/Overview
```

```task
id: T5-009
title: My transactions page
owner: VK
support: YV
priority: P0
status: COMPLETED
evidence: Built TransactionsPage (filterable by status, riskClassification, transactionType, from/to dates, sort; paginated table with RiskBadge, StatusBadge, and RiskScoreLabel carrying 'Risk score (rule-based indicator)' and 'Not a probability of fraud' tooltip; customer-only detail Drawer displaying customerSummary list, RiskScoreLabel, assessed timestamp, and alert link without any admin-only fields) and wired /customer/transactions in App.tsx. Verified Prettier clean on all T5-009 files, npm run lint (0 errors/warnings), and tsc -b && vite build (green in 1.07s).
completed: 2026-12-04
depends: T5-005, T3-013
requires: FR-CDB-02
est: 150
description: Build the filterable, paginated transaction table with risk and status badges and a drawer showing the customer-view explanation (customerSummary list), score and alert link.
acceptance:
  - Filters, pagination and drawer work; UI never shows admin-only fields
  - Score is labelled "Risk score (rule-based indicator)" with the not-a-probability tooltip
deliverables:
  - pages/customer/Transactions
```

```task
id: T5-010
title: My alerts page
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented AlertsPage.tsx with status filter, alert cards, C7 detail drawer (no notes/findings), loading/empty/error states; verified format:check, lint, and build
completed: 2026-12-04
depends: T5-005, T4-004
requires: FR-CDB-03
est: 100
description: Build alert cards with severity, score, classification, investigation status and transaction summary; a detail drawer from C7; no notes or findings shown.
acceptance:
  - Cards and drawer render C6/C7 data with all three states; no investigation notes or findings visible
deliverables:
  - pages/customer/Alerts
```

```task
id: T5-011
title: Notification bell
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Implemented NotificationBell (unread badge, periodic 15s TanStack Query refresh, mark read on click, mark all read, Esc/outside-click keyboard handling, aria-live polite status) and wired it into CustomerLayout headerRight; npm run format, npm run lint, and npm run build green
completed: 2026-12-04
depends: T5-005, T4-005
requires: FR-CDB-03, FR-NTF-01
est: 90
description: Build the layout notification dropdown - latest notifications, unread badge, mark read on click, mark all read, periodic refresh via TanStack Query.
acceptance:
  - Unread count updates after mark read and after a new alert is created
  - Dropdown is keyboard accessible with an aria-live update
deliverables:
  - components/NotificationBell
```

```task
id: T5-012
title: Simulator - manual transaction panel
owner: VK
support: YV
priority: P0
status: COMPLETED
evidence: Built SimulatorPage (permanent 'Simulated transactions only.' banner visible across all tabs + accessible tab shell for Manual/Auto/Scenarios) and ManualTransactionPanel (validated amount/merchant/type/location form backed by /api/v1/reference/locations and /api/v1/customer/transactions, inline RFC 7807 field & server error display, screening result card handling APPROVED/FLAGGED/BLOCKED outcomes with StatusBadge, RiskBadge, FR-RSK-05 RiskScoreLabel, and customer-safe triggered rule summaries) and wired /customer/simulator in App.tsx. Verified Prettier clean on all T5-012 files, npm run lint (0 errors/warnings), and tsc -b && vite build (green in 1.03s).
completed: 2026-12-04
depends: T5-005, T3-013, T2-005
requires: FR-CDB-04, FR-TXN-02
est: 100
description: Build the manual form (amount, merchant, type, location) and the result card showing status, score, classification and customer-facing rule summaries, with the permanent banner "Simulated transactions only."
acceptance:
  - Submitting shows the result card for approved, flagged and blocked outcomes; server errors shown inline
  - Banner is visible on the whole simulator page
deliverables:
  - pages/customer/Simulator (manual panel)
```

```task
id: T5-013
title: Simulator - automatic simulation panel
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Added AutoSimulationPanel (count/interval inputs clamped to /simulator/limits incl. remaining cap, Start/Stop, status polled every 2 s only while RUNNING via refetchInterval, 409 SIMULATION_ALREADY_RUNNING/CAPACITY_REACHED/CAP_REACHED mapped to readable messages) wired into SimulatorPage; npm run lint (0 problems), prettier check on changed files, tsc -b && vite build passed.
completed: 2026-12-04
depends: T5-012, T2-010
requires: FR-SIM-01, FR-CDB-04
est: 100
description: Build count and interval inputs bounded by the limits endpoint, Start and Stop, live status polled every 2 seconds while RUNNING, display of 409 conflicts.
acceptance:
  - Inputs cannot exceed the limits; progress updates every 2 s and polling stops when finished
  - 409 codes are shown as readable messages
deliverables:
  - automatic simulation panel
```

```task
id: T5-014
title: Simulator - fraud scenario panel
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Implemented FraudScenarioPanel (all 8 scenario catalogue cards with Run button, expectedRules vs triggeredRules comparison, generated transactions table, SCENARIO_NOT_READY wait-time message and SIMULATION_CAP_REACHED error banner) wired into SimulatorPage; npm run lint, prettier check on changed files, and tsc -b && vite build passed.
completed: 2026-12-04
depends: T5-012, T3-018
requires: FR-SIM-02, FR-CDB-04
est: 100
description: Build the scenario catalogue cards with Run, result view comparing expected and triggered rules, SCENARIO_NOT_READY message with wait time and cap message.
acceptance:
  - Each of the 8 scenarios can be run and shows expected vs triggered rules
  - The not-ready and cap conflicts show readable messages with the wait time
deliverables:
  - scenario panel
```

```task
id: T5-015
title: My profile page
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Implemented read-only customer ProfilePage (C1: name, email, registeredLocation, memberSince) with loading/empty/error states and wired /customer/profile in App.tsx; npm run format, npm run lint, and npm run build green
completed: 2026-12-04
depends: T5-005, T1-016
requires: FR-CDB-05
est: 40
description: Build the read-only profile page (name, email, registered location, member since).
acceptance:
  - Shows the C1 data read-only with the three states
deliverables:
  - pages/customer/Profile
```

```task
id: T5-016
title: Admin overview page
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Implemented admin OverviewPage (6 StatCards from D1, RiskDistributionChart from D2, ActivityTrendChart with 7/14/30d selector from D3, recent 5 alerts table from D6 linking to /admin/alerts/:alertId) and wired /admin index in App.tsx; npm run format, npm run lint, and npm run build green
completed: 2026-12-04
depends: T5-008, T5-005, T4-013, T4-006
requires: FR-ADM-01
est: 150
description: Build stat cards (total, normal, suspicious, high-risk, blocked, open alerts), risk-distribution donut, activity trend with 7/14/30 day selector and the recent alerts table linking to detail.
acceptance:
  - Cards and charts equal D1-D3 data; day selector refetches; recent alerts link to detail
deliverables:
  - pages/admin/Overview
```

```task
id: T5-017
title: Admin transactions page
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Implemented admin TransactionsPage (search q, status, riskClassification, transactionType, date range, pagination, customer name, RiskBadge, RiskScoreLabel, StatusBadge) and TransactionDetailDrawer (score, rawScore, explanation, per-rule reasons/evidence, collapsible configSnapshot) and wired /admin/transactions in App.tsx; npm run format, npm run lint, and npm run build green
completed: 2026-12-04
depends: T5-005, T2-007, T3-013
requires: FR-ADM-02
est: 180
description: Build search box, filters, date range, table with customer name and badges, and a detail drawer with score, raw score, per-rule reasons and evidence and a collapsible configuration snapshot.
acceptance:
  - Search and every filter work; drawer shows the full admin explanation
  - Score labelled as a rule-based indicator with the tooltip
deliverables:
  - pages/admin/Transactions
```

```task
id: T5-018
title: Admin fraud alerts list page
owner: YW
support: SK
priority: P0
status: COMPLETED
evidence: Implemented admin AlertsPage (investigationStatus, riskClassification, from/to filters, newest-first sort, pagination, SeverityBadge with icon+text, RiskBadge, RiskScoreLabel, InvestigationStatusBadge, link to /admin/alerts/:alertId) and wired /admin/alerts in App.tsx; npm run format, npm run lint, and npm run build green
completed: 2026-12-04
depends: T5-005, T4-006
requires: FR-ADM-03
est: 100
description: Build the alerts table with filters (status, classification), newest first, severity icon and link to the alert detail route.
acceptance:
  - Filters and pagination work; urgent severity is distinct by icon and text
deliverables:
  - pages/admin/Alerts
```

```task
id: T5-019
title: Admin alert detail and investigation page
owner: SK
support: VK
priority: P0
status: COMPLETED
evidence: Implemented AlertDetailPage.tsx with header, transaction/rule breakdown, customer panel with last 10 transactions, notes timeline + form, change-status panel with confirm modal and 409 handling, status history, case card, and immutability notice; verified format:check, lint, and build
completed: 2026-12-04
depends: T5-018, T4-006, T4-008, T4-009
requires: FR-ADM-03, FR-INV-02, FR-INV-03, FR-INV-05
est: 240
description: Build the alert detail page - header, transaction and rule breakdown, customer panel with last 10 transactions, notes timeline with add-note form, change-status panel with confirm modal and required findings or reason, status history timeline, case card, and a note that the transaction status is unchanged by outcome.
acceptance:
  - All legal transitions work from the UI; illegal ones are not offered and 409 is shown readably
  - Findings and reason fields are required and length-validated; history and notes update after actions
deliverables:
  - pages/admin/AlertDetail
```

```task
id: T5-020
title: Admin customers pages
owner: YV
support: VK
priority: P0
status: COMPLETED
evidence: Implemented admin CustomersPage (search q, enabled filter, batch transactionCount/alertCount table, pagination) and CustomerDetailPage (profile metadata, stat cards, byClassification and byStatus breakdowns, filterable D14 transaction history table) wired into App.tsx; npm run lint, prettier check on changed files, and tsc -b && vite build passed.
completed: 2026-12-04
depends: T5-005, T4-011
requires: FR-ADM-04, FR-CUS-02
est: 150
description: Build the customers list (search and enabled filter) and detail page with statistics and transaction history table.
acceptance:
  - Search, filter, statistics and history match D12-D14
deliverables:
  - pages/admin/Customers, CustomerDetail
```

```task
id: T5-022
title: Admin detection rules page
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: Implemented RulesPage.tsx with per-rule cards, weight-sum indicator, classification thresholds card, inline server validation, and 409 conflict reload; verified npm run lint and npm run build
completed: 2026-12-04
depends: T5-005, T3-015
requires: FR-ADM-05, FR-CFG-01, FR-CFG-02
est: 240
description: Build one card per rule (enabled switch, weight, parameters with units and ranges, per-card Save sending the version, 409 message), weight-sum indicator with warning, classification thresholds card, inline server validation, updatedBy and updatedAt.
acceptance:
  - Saving valid values updates the rule; invalid values show server field errors; stale version shows the reload message
  - Weight sum and thresholds card behave as in DESIGN 11.4
deliverables:
  - pages/admin/Rules
```

```task
id: T5-023
title: Admin fraud cases pages
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Implemented FraudCasesPage (defaults to CONFIRMED_FRAUD & FALSE_POSITIVE with status and date filters, pagination) and FraudCaseDetailPage (final findings, alert & transaction summaries, investigation notes, full status history timeline, and links to alert, transaction, and customer) wired into App.tsx; npm run lint, prettier check on changed files, and tsc -b && vite build passed.
completed: 2026-12-04
depends: T5-005, T4-009
requires: FR-ADM-06, FR-CAS-02
est: 120
description: Build the cases list with filters (status, date) and the case detail with findings, notes, history and links to the alert and transaction.
acceptance:
  - List defaults to CONFIRMED_FRAUD and FALSE_POSITIVE; detail shows full history
deliverables:
  - pages/admin/Cases, CaseDetail
```

```task
id: T5-024
title: Admin audit logs page
owner: YW
support: SK
priority: P0
status: COMPLETED
evidence: Implemented AuditLogsPage (actor, action, entityType, date range filters, pagination, expandable JSON details, loading/empty/error states) and wired /admin/audit-logs in App.tsx; npm run format, npm run lint, and npm run build green
completed: 2026-12-04
depends: T5-005, T4-010
requires: FR-ADM-07, FR-AUD-02
est: 90
description: Build the audit table with filters (actor, action, entity type, date range) and expandable JSON details.
acceptance:
  - Filters and pagination work; details expand without exposing secrets
deliverables:
  - pages/admin/AuditLogs
```

```task
id: T5-025
title: Risk wording, accessibility and responsive pass
owner: VK
support: YW
priority: P0
status: COMPLETED
evidence: Audited all DESIGN 11.2 routes and shared UI components, verified banned-word scan (0 probability claims), format:check, lint, and build; documented checklist in docs/evidence/accessibility-and-wording-checklist.md
completed: 2026-12-04
depends: T5-006, T5-007, T5-009, T5-010, T5-011, T5-012, T5-013, T5-014, T5-015, T5-016, T5-017, T5-019, T5-020, T5-022, T5-023, T5-024
requires: NFR-USA-01, FR-RSK-05
est: 180
description: Audit every screen - risk-score wording and tooltip, banned words absent, keyboard operability, labels and aria, contrast, non-color status, responsive checks at 360/768/1024/1280, loading/empty/error states.
acceptance:
  - Checklist covers every route of DESIGN 11.2 with pass or fixed notes; searching the UI source finds no "probability" claim
  - Keyboard-only walkthrough of login, simulator, alert investigation and rules works
deliverables:
  - Accessibility checklist in docs/evidence and fixes
```

```task
id: T5-026
title: Frontend-backend integration pass
owner: VK
support: YV, SK
priority: P0
status: COMPLETED
evidence: docs/evidence/frontend-backend-integration-notes.md
completed: 2026-12-04
depends: T5-025, T4-020
requires: FR-UI-01, FR-CDB-04, FR-ADM-03
est: 180
description: Run every page against the real backend, fix contract mismatches in either side (logging each in the Change and Decision Log if a document must change), and verify the main customer and administrator flows work end to end.
acceptance:
  - Every route renders real data without console errors; contract mismatches fixed
  - Customer flow (register, simulate, see alert) and admin flow (open alert, investigate, tune rule) complete in the browser
deliverables:
  - Fixes and integration notes
```

```task
id: T5-027
title: Phase 5 gate
owner: YV
support: VK, YW, SK
priority: P0
status: COMPLETED
evidence: docs/evidence/phase-5-gate.md (npm ci, format:check, lint, build, 0 banned wording, 0 secrets)
completed: 2026-12-04
depends: T5-026
requires: FR-UI-01, NFR-USA-01
est: 45
description: Verify the frontend from a clean checkout.
acceptance:
  - npm ci, npm run lint and npm run build succeed; every DESIGN 11.2 route works for the right role only
  - No secret committed; no banned wording; evidence recorded
deliverables:
  - Gate evidence note
```

### Enhancements (P1)

```task
id: T5-021
title: Customer enable and disable control
owner: YV
support: VK
priority: P1
status: COMPLETED
evidence: Added Enable/Disable account button, confirmation Modal, and toast/error handling to CustomerDetailPage.tsx calling adminCustomersApi.updateStatus (D15); verified with eslint, vitest (19/19 across 5 files including CustomerDetailPage.test.tsx), and tsc -b && vite build.
completed: 2026-12-05
depends: T5-020, T4-012
requires: FR-CUS-03
est: 60
description: Add the Enable/Disable button with confirm modal to the customer detail page using D15.
acceptance:
  - Action asks for confirmation, shows a toast and refreshes the status; failures show the error
deliverables:
  - customer detail change
```

---

## Phase 6 — Testing, validation and SonarQube

> Backend-quality tasks start after the Phase 4 gate (parallel with the frontend, CD-012).

### Mandatory (P0)

```task
id: T6-001
title: Enforce JaCoCo coverage thresholds
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Configured JaCoCo check executions in backend/pom.xml (70% overall, 90% fraud, 90% risk with documented exclusions) and verified ./mvnw.cmd -B -ntp clean verify passes (94.26% overall, 92.90% fraud, 96.50% risk)
completed: 2026-12-04
depends: T4-020
requires: DR-TST-01, NFR-TST-02
est: 60
description: Enable the JaCoCo check goal with the TECH_RULES 10.4 rules - overall line coverage at least 70 percent and packages fraud and risk at least 90 percent - and document exclusions with reasons.
acceptance:
  - ./mvnw verify fails when coverage is lowered below a threshold (demonstrated once and reverted)
  - Exclusions are listed in pom.xml with a justification each
deliverables:
  - pom.xml JaCoCo configuration
```

```task
id: T6-002
title: Coverage gap analysis and test completion
owner: VK
support: SK, YV
priority: P0
status: COMPLETED
evidence: docs/evidence/coverage-gap-and-10.3-traceability.md
completed: 2026-12-04
depends: T6-001
requires: NFR-TST-02, NFR-TST-01
est: 240
description: Review the JaCoCo report class by class, write missing meaningful tests (behaviour, not line-chasing) until the thresholds are met, and confirm every TECH_RULES 10.3 edge case has a named test.
acceptance:
  - Overall at least 70 percent and fraud/risk at least 90 percent line coverage with the check passing
  - A 10.3 traceability list maps each edge case to a test name
deliverables:
  - new tests, traceability list in docs/evidence
```

```task
id: T6-003
title: Test and coverage reporting
owner: VK
support: YW
priority: P0
status: COMPLETED
evidence: Standardized Surefire, Failsafe, and JaCoCo report paths and recorded measured test counts (281 tests, 0 failures) and coverage (94.26% overall, 92.90% fraud, 96.50% risk) in docs/evidence/test-and-coverage-summary.md
completed: 2026-12-04
depends: T6-001
requires: DR-TST-01, DOC-04
est: 60
description: Standardize where Surefire, Failsafe and JaCoCo reports are produced, make them readable by Jenkins, and write a short test-results summary stored under docs/evidence.
acceptance:
  - Reports are produced at documented paths by ./mvnw verify
  - Summary lists test counts, failures and coverage for the current commit
deliverables:
  - docs/evidence test summary, report path notes
```

```task
id: T6-004
title: SonarQube project and local analysis
owner: YW
support: SK
priority: P0
status: COMPLETED
evidence: Configured SonarQube Maven properties in backend/pom.xml (sonar.projectKey=fraud-detection-system, JaCoCo XML & Surefire/Failsafe report paths, coverage exclusions matching JaCoCo, and sonar.scm.disabled/exclusions.disabled=true for SHA-256 Git repo per CD-015). Ran .\mvnw.cmd -B -ntp sonar:sonar with SONAR_TOKEN from env; CE task e4821f8b-1567-4418-b47c-980703084a0d succeeded (coverage=89.6%, tests=281, bugs=2, vulnerabilities=4, code_smells=1, duplication=0.8%, hotspots=0). Recorded in docs/evidence/sonarqube-local-analysis.md.
completed: 2026-12-04
depends: T6-001, T0-005
requires: DR-SNR-01
est: 90
description: Configure the Sonar properties per TECH_RULES 14 and run ./mvnw sonar:sonar against the local SonarQube importing JaCoCo coverage and test results.
acceptance:
  - Analysis completes and the dashboard shows coverage, tests, bugs, vulnerabilities, smells and duplication
  - Token is supplied from the environment, not committed
deliverables:
  - Sonar configuration, dashboard evidence
```

```task
id: T6-005
title: Define and assign the Fraud Detection Quality Gate
owner: YW
support: SK
priority: P0
status: COMPLETED
evidence: docs/evidence/sonarqube-quality-gate.md (Fraud Detection Gate created with TECH_RULES 14.3 conditions and assigned to fraud-detection-system; verified via Web API)
completed: 2026-12-04
depends: T6-004
requires: DR-SNR-02
est: 60
description: Create the custom Quality Gate of TECH_RULES 14.3 in SonarQube, assign it to the project and record the conditions.
acceptance:
  - Gate conditions equal TECH_RULES 14.3 and are assigned to the project
  - Gate status is visible in the dashboard and via the web API
deliverables:
  - Quality Gate configuration screenshot and notes
```

```task
id: T6-006
title: Fix SonarQube findings
owner: YV
support: SK, VK
priority: P0
status: COMPLETED
evidence: docs/evidence/sonarqube-findings-resolution.md (Quality Gate Fraud Detection Gate PASSED/OK, 0 open issues, 0 bugs, 0 vulnerabilities, 89.4% coverage, 282 tests)
completed: 2026-12-04
depends: T6-005
requires: DR-SNR-01, DR-SNR-02
est: 180
description: Fix all Blocker and Critical issues and every issue needed for the Quality Gate to pass; genuine false positives get a written justification in Sonar; thresholds are never lowered.
acceptance:
  - Quality Gate shows Passed on main code with the unmodified gate
  - No Blocker or Critical issue remains; each false positive has a justification
deliverables:
  - fixes, Sonar dashboard evidence
```

```task
id: T6-007
title: Security review checklist
owner: SK
support: YW
priority: P0
status: COMPLETED
evidence: Audited codebase, SecurityConfig, .env.example, infra/docker-compose.yml, and git history against TECH_RULES §8; documented checklist in docs/evidence/security-review-checklist.md
completed: 2026-12-04
depends: T4-020
requires: NFR-SEC-01, NFR-SEC-02, NFR-SEC-03, NFR-SEC-04
est: 120
description: Review the codebase and repository against TECH_RULES section 8 - secrets, error leakage, headers, CORS, validation, logging of sensitive data, no real payment data, dependency check - and fix findings.
acceptance:
  - Checklist covers each rule of TECH_RULES 8 with pass or fixed notes
  - Repository and Git history contain no secret; logs contain no password, hash or token
deliverables:
  - checklist in docs/evidence, fixes
```

```task
id: T6-016
title: Module boundary review
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: Completed module boundary audit against TECH_RULES §3.2: eliminated cross-module entity/repository imports (TransactionProcessingService -> AlertSummaryView; AdminAlertQueryService & InvestigationService -> AlertQueryService & AlertService) and eliminated all module dependency cycles via published ports (CustomerDirectoryPort, CustomerAlertTransactionPort, CustomerTransactionStatsPort, CustomerAlertCountPort). Static audit confirmed 0 violations, 0 cycles, 0 controller repo calls, 0 fraud->transaction imports; documented in docs/evidence/module-boundary-review.md; full ./mvnw -B -ntp verify passed (140 unit + 141 IT green).
completed: 2026-12-04
depends: T4-020
requires: NFR-MNT-01
est: 90
description: Review all imports against TECH_RULES 3.2 - no cross-module repository or entity use, no cross-module joins outside analytics, no package cycles, fraud independent of transaction - and fix violations.
acceptance:
  - Import review shows no violation; findings and fixes listed
  - Controllers contain no business logic and call no repository
deliverables:
  - review notes in docs/evidence, fixes
```

```task
id: T6-020
title: Phase 6 gate
owner: YV
support: VK, YW, SK
priority: P0
status: COMPLETED
evidence: docs/evidence/phase-6-gate.md (282/282 backend tests + JaCoCo green, SonarQube Fraud Detection Gate PASSED/OK, frontend lint/build green, 0 secrets)
completed: 2026-12-04
depends: T6-002, T6-003, T6-005, T6-006, T6-007, T6-016, T5-027
requires: NFR-TST-02, DR-SNR-02
est: 60
description: Verify testing and quality as a whole.
acceptance:
  - ./mvnw -B clean verify green with enforced coverage; SonarQube Quality Gate passed
  - Frontend lint and build still green; no secret committed
deliverables:
  - Gate evidence note
```

### Enhancements (P1)

```task
id: T6-008
title: Postman collection
owner: VK
support: YV
priority: P1
status: COMPLETED
evidence: tests/postman/fraud-detection.postman_collection.json, tests/postman/fraud-detection.postman_environment.json (Newman: 43 requests, 83/83 assertions passed)
completed: 2026-12-04
depends: T4-020, T0-012
requires: NFR-TST-03
est: 180
description: Build the Postman collection with environment, login script storing tokens, folders per module and assertions for status, fields and error codes.
acceptance:
  - Collection covers every endpoint of DESIGN section 10
  - Running the whole collection against a fresh backend passes
deliverables:
  - tests/postman collection and environment (no secrets)
```

```task
id: T6-009
title: Postman run and evidence
owner: VK
support: SK
priority: P1
status: COMPLETED
evidence: docs/evidence/postman-run-summary.json (commit a5c3d08, 43/43 requests, 83/83 assertions passed, 0 failures)
completed: 2026-12-04
depends: T6-008
requires: NFR-TST-03
est: 60
description: Run the collection, export the result and store it with the commit hash and environment details.
acceptance:
  - Exported run result with pass counts stored in docs/evidence
deliverables:
  - docs/evidence Postman results
```

```task
id: T6-010
title: JMeter test plan
owner: VK
support: YW
priority: P1
status: COMPLETED
evidence: tests/jmeter/fraud-detection-load-plan.jmx, tests/jmeter/README.md (JMeter 5.6.3 non-GUI smoke run: 47/47 samples passed, 0.00% error)
completed: 2026-12-04
depends: T4-020, T0-012
requires: NFR-PERF-01
est: 150
description: Build the JMeter plan - login, create transaction, list transactions; parameterized threads, ramp-up and host; unique customers per thread plus a same-customer concurrency scenario.
acceptance:
  - Plan runs in non-GUI mode with parameters and writes result files
  - Data setup and cleanup are documented and repeatable
deliverables:
  - tests/jmeter plan and notes
```

```task
id: T6-011
title: JMeter runs at 10, 25 and 50 users
owner: VK
support: YW
priority: P1
status: COMPLETED
evidence: docs/evidence/jmeter-baseline-results.md (10/25/50 virtual users, 0.00% error, 25-user p95 333ms overall / 32-43ms transactions)
completed: 2026-12-04
depends: T6-010
requires: NFR-PERF-01
est: 120
description: Execute the plan at 10, 25 and 50 virtual users and record response time (average, p95), throughput, error rate and machine specification.
acceptance:
  - Results table for each load level with machine specification stored
  - Raw result files stored; no claim exceeds the measurements
deliverables:
  - docs/evidence JMeter results
```

```task
id: T6-012
title: Concurrent simulation validation
owner: YV
support: VK
priority: P1
status: COMPLETED
evidence: Implemented ConcurrentSimulationValidationIT and verified 20 concurrent auto-simulation runs completing cleanly, 21st concurrent run rejected with 409 SIMULATION_CAPACITY_REACHED, 6 parallel fraud scenarios producing deterministic expectedRulesTriggered=true results, bounded auto-sim-* thread count (<=20), and 0 live auto-sim-* threads + 0 active/awaiting Hikari connections after shutdown; documented in docs/evidence/concurrent-simulation-validation.md.
completed: 2026-12-04
depends: T4-020
requires: NFR-TST-03, NFR-REL-01, NFR-REL-02
est: 90
description: Run many customers with automatic simulations and scenarios at once and verify bounds, thread counts, deterministic results and clean shutdown.
acceptance:
  - 20 concurrent runs respect limits; the 21st is rejected; no thread or connection leaks after shutdown
deliverables:
  - validation notes in docs/evidence
```

```task
id: T6-013
title: Record measured performance targets
owner: VK
support: YV
priority: P1
status: COMPLETED
evidence: Recorded measured JMeter 5.6.3 performance targets from T6-011 (docs/evidence/jmeter-baseline-results.md on Ryzen 7 7840HS 8C/16T 15.3 GB and docs/evidence/jmeter-load-results.md on i7-10750H 6C/12T 15.78 GiB) in PRD.md section 7 (NFR-PERF-01) and README.md, logged as approved CD-017 per CD-010 (0.00% error across 10/25/50 users; warm 25-user p95 285-333 ms overall / 32-35 ms unique POST / 43-57 ms same-customer POST; warm 50-user p95 289-408 ms overall / 32-35 ms unique POST / 49-99 ms same-customer POST; target p95 <= 450 ms overall and <= 100 ms POST at 25-50 users with <1% error). Verified python next_task.py validate passes with 0 errors.
completed: 2026-12-05
depends: T6-011, T6-012, T6-014
requires: NFR-PERF-01
est: 75
description: Replace the PRD section 7 performance hypothesis with targets taken from measured results (change requires approval in the Change and Decision Log).
acceptance:
  - PRD section 7 and README quote only measured numbers with the machine specification
deliverables:
  - updated PRD section 7 and README (via approved log entry)
```

```task
id: T6-014
title: Database performance checks
owner: YW
support: SK
priority: P1
status: COMPLETED
evidence: Seeded 100,000 synthetic transactions across 100 customers (+10,000 risk_assessments and fraud_alerts) in PostgreSQL frauddb_test, ran EXPLAIN (ANALYZE, BUFFERS) across all 7 history-adapter queries, 3 list queries, and 3 analytics queries, verified all history/list queries use V2/V4 composite indexes (<7ms), recorded plans and slow-query timings in docs/evidence/db-explain-analyze.md, and restored clean V3 seed state.
completed: 2026-12-04
depends: T4-020
requires: NFR-PERF-02, NFR-TST-03
est: 150
description: Generate about 100,000 synthetic transactions and run EXPLAIN ANALYZE on history-adapter queries, list endpoints and analytics queries; record plans and timings.
acceptance:
  - Each history query uses the intended composite index; slow queries are listed with timings
deliverables:
  - docs/evidence EXPLAIN notes
```

```task
id: T6-015
title: End-to-end workflow validation
owner: VK
support: YV, SK, YW
priority: P1
status: COMPLETED
evidence: docs/evidence/e2e-workflow-validation.md (all 8 scenarios, notifications, CONFIRMED_FRAUD/reopen/FALSE_POSITIVE, rule tuning, cases & audits passed)
completed: 2026-12-04
depends: T5-027, T6-009
requires: NFR-TST-03
est: 150
description: Execute and record a written end-to-end checklist through the browser - register, simulate each scenario, receive notification, administrator investigates to each final status, tunes a rule, reviews audit and cases.
acceptance:
  - Each checklist step has pass or fail with screenshot or note; failures logged and fixed
deliverables:
  - E2E checklist results in docs/evidence
```

```task
id: T6-017
title: Index tuning migration if required
owner: YW
support: SK
priority: P1
status: COMPLETED
evidence: Recorded Index Tuning Assessment in docs/evidence/db-explain-analyze.md: no V6 migration needed because all 7 history-adapter queries and 3 list queries use V2/V4 composite indexes (<6.4 ms on 100k rows) and analytics aggregations scan full windows cleanly (<134 ms).
completed: 2026-12-04
depends: T6-014
requires: NFR-PERF-02
est: 75
description: If T6-014 shows a missing or unused index, add migration V6 with evidence from EXPLAIN before and after; otherwise record that no change is needed.
acceptance:
  - Either V6 is added with before/after plans, or a note states no change is needed
deliverables:
  - V6 SQL file or note
```

### Enhancements (P2)

```task
id: T6-018
title: Vitest and React Testing Library setup with core tests
owner: VK
support: YW
priority: P2
status: COMPLETED
evidence: Configured Vitest 5.1.2 + React Testing Library + @testing-library/jest-dom + @testing-library/user-event + jsdom in frontend/ (vitest.config.ts, src/test/setup.ts, npm test script) and added 4 test suites (17 tests): BadgesAndScore.test.tsx (RiskBadge, StatusBadge, SeverityBadge, InvestigationStatusBadge, RiskScoreLabel FR-RSK-05 wording/tooltip), UiPrimitives.test.tsx (Button, Input, Select, Table, Pagination, Modal, Drawer), RequireRole.test.tsx (loading, unauthenticated -> /login, role mismatch -> /403, allowed outlet), and LoginPage.test.tsx (client validation, customer/admin redirects, inline RFC 7807 error banner). Verified npm test (4 files, 17/17 passed), npm run format:check (clean), npm run lint (0 errors), and npm run build (tsc -b && vite build green).
completed: 2026-12-04
depends: T5-027
requires: NFR-TST-04, OPT-TST-01
est: 180
description: Configure Vitest and React Testing Library and test UI primitives, badges, auth routing and forms.
acceptance:
  - npm test passes; badges, RequireRole and login form have tests
deliverables:
  - frontend test setup and tests
```

```task
id: T6-019
title: Expanded frontend component tests
owner: YV
support: VK
priority: P2
status: COMPLETED
evidence: Added expanded frontend component tests for data tables (CustomersPage.test.tsx, TransactionsPage.test.tsx), simulator panels (SimulatorPanels.test.tsx), and investigation form (AlertDetailPage.test.tsx) using mocked APIs; verified npm run lint, npm test (9 files, 27/27 passed), and npm run build (tsc -b && vite build).
completed: 2026-12-05
depends: T6-018
requires: OPT-TST-01, NFR-TST-04
est: 180
description: Add tests for pages with data tables, the simulator panels and the investigation form using mocked API responses.
acceptance:
  - Tests cover the listed pages and run in npm test
deliverables:
  - additional frontend tests
```

---

## Phase 7 — Jenkins CI/CD and Artifactory integration

> T7-001…T7-004 start early (parallel DevOps track, CD-012); publishing tasks need the Phase 6 Quality Gate.

### Mandatory (P0)

```task
id: T7-001
title: Jenkins tools, credentials and SonarQube integration
owner: YW
support: SK
priority: P0
status: COMPLETED
evidence: Configured JDK 21 tool, SonarQube server (http://sonarqube:9000), webhook (http://jenkins:8080/sonarqube-webhook/), and Jenkins credentials (sonar-token, artifactory-credentials, fraud-test-db); verified with test pipeline (masking **** and Sonar status UP); documented in docs/infra/JENKINS_SETUP.md
completed: 2026-12-04
depends: T1-020, T0-005, T0-006, T0-007
requires: DR-JEN-01, DR-JEN-02, NFR-SEC-01
est: 120
description: Configure Jenkins tools (JDK 21), the SonarQube server and webhook, and credentials sonar-token, artifactory-credentials, fraud-test-db with the IDs of TECH_RULES 15.1.
acceptance:
  - Credentials exist only in Jenkins and are masked in console output
  - Test job can use Sonar server and credentials; SonarQube webhook to Jenkins is configured
deliverables:
  - Jenkins configuration notes (no secrets)
```

```task
id: T7-002
title: Jenkinsfile with stages 1 to 5
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Created root Jenkinsfile with options, pollSCM, and stages 1-5 (Checkout via CLI git per CD-015, Verify tooling, Build, Unit tests, Integration tests & coverage check using fraud-test-db against postgres:5432); Jenkins fraud-detection-pipeline build #6 green (73 ITs passed, JaCoCo report 102 classes, Finished: SUCCESS)
completed: 2026-12-04
depends: T7-001, T1-020
requires: DR-JEN-01, DR-TST-01, DR-MVN-01
est: 180
description: Create the root Jenkinsfile per TECH_RULES 15 with options, SCM polling and stages Checkout, Verify tooling, Build, Unit tests, Integration tests and coverage check.
acceptance:
  - A pipeline run on main executes stages 1-5 green; a compile error or failing test fails the build
  - Integration tests reach postgres by service name using fraud-test-db credentials
deliverables:
  - Jenkinsfile (stages 1-5)
```

```task
id: T7-003
title: Pipeline stage 6 - test and coverage reports
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Added Stage 6 (Coverage & test reports) and post { always } junit, jacoco, and archiveArtifacts steps to Jenkinsfile (commit 680489e). Verified on Jenkins build #50 (SUCCESS): JUnit pass=281 fail=0 skip=0, JaCoCo line=94% (3128/3319), artifacts=645.
completed: 2026-12-04
depends: T7-002, T6-003
requires: DR-TST-01, DOC-04
est: 60
description: Publish JUnit and JaCoCo reports in Jenkins for every build, even on failure.
acceptance:
  - Test results and coverage are visible per build, including failed builds
deliverables:
  - Jenkinsfile stage 6 and post section
```

```task
id: T7-004
title: Pipeline stages 7 and 8 - SonarQube and Quality Gate
owner: YW
support: SK
priority: P0
status: COMPLETED
evidence: Jenkinsfile stages 7-8 (SonarQube analysis + waitForQualityGate abortPipeline: true); Jenkins Build #6 Finished: SUCCESS (134s, JaCoCo 94.17% line, Quality Gate OK)
completed: 2026-12-05
depends: T7-003, T6-005
requires: DR-SNR-01, DR-SNR-02, DR-JEN-02
est: 120
description: Add the SonarQube analysis stage and waitForQualityGate with abortPipeline (main only unless T0-003 proved branch analysis).
acceptance:
  - Analysis result appears in SonarQube for each main build; a failed gate aborts the pipeline
deliverables:
  - Jenkinsfile stages 7-8
```

```task
id: T7-005
title: Pipeline stages 9 and 10 - package and publish
owner: YW
support: SK
priority: P0
status: COMPLETED
evidence: Jenkinsfile stages 9-10 + infra/jenkins/maven-settings.xml; Jenkins Build #9 Finished: SUCCESS (217s, 94.35% JaCoCo, Quality Gate OK, JAR + SHA-256 archived, deployed to fraud-detection-maven-local as deployer)
completed: 2026-12-05
depends: T7-004, T0-006
requires: DR-ART-01, DR-JEN-02
est: 150
description: Add Package (archive JAR and SHA-256) and Publish to Artifactory (main and success only, deployer credentials through settings.xml, version 1.0.0-SNAPSHOT).
acceptance:
  - A green main build publishes the JAR to fraud-detection-maven-local
  - Feature-branch builds never publish; credentials never appear in logs
deliverables:
  - Jenkinsfile stages 9-10, Maven settings handling
```

```task
id: T7-006
title: SCM polling and multibranch job
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: Configured fraud-detection-pipeline with H/5 * * * * polling (CLI-git SHA-256 change detection per CD-014/CD-015) and manual trigger; verified build #7 SUCCESS (Commit e665e7884de6) and documented job config in docs/infra/JENKINS_SETUP.md
completed: 2026-12-04
depends: T7-002, T0-011
requires: DR-JEN-01
est: 60
description: Configure the multibranch or pipeline-from-SCM job with polling H/5 * * * * and manual trigger (D-14).
acceptance:
  - A push to a feature branch starts a build within about 5 minutes; main builds likewise
deliverables:
  - Jenkins job configuration notes
```

```task
id: T7-007
title: Demonstrate that a failing test blocks publishing
owner: YV
support: VK, YW
priority: P0
status: COMPLETED
evidence: Demonstrated failing test blocks publishing on temporary branch demo/t7-007-failing-test via Jenkins job fraud-detection-pipeline-t7-007-demo #1 (failed at Stage 4 Unit tests on FailingPipelineGateDemoTest, Stages 5-10 skipped, Artifactory 1.0.0-SNAPSHOT unchanged); deleted demo branch and temp job, recorded evidence in docs/evidence/failing-test-blocks-publishing.md.
completed: 2026-12-05
depends: T7-005
requires: DR-JEN-02, DR-TST-01
est: 75
description: On a temporary demo branch add a deliberately failing test, run the pipeline and show the build fails before publishing; remove the demo branch afterwards.
acceptance:
  - Build log shows failure at the test stage and Artifactory contains no new artifact
  - Evidence stored; demo branch deleted and main untouched
deliverables:
  - build log and Artifactory screenshot in docs/evidence
```

```task
id: T7-008
title: Demonstrate that a failed Quality Gate blocks publishing
owner: YV
support: SK, YW
priority: P0
status: COMPLETED
evidence: Assigned temporary Strict Demo Gate (coverage < 100) to fraud-detection-system without editing Fraud Detection Gate, ran Jenkins build #50 which aborted at Stage 8 (waitForQualityGate ERROR) and skipped Package/Publish to Artifactory (Artifactory unchanged at 11 items), restored Fraud Detection Gate (7 conditions verified) and deleted demo gate; recorded in docs/evidence/failed-quality-gate-blocks-publishing.md.
completed: 2026-12-05
depends: T7-005
requires: DR-JEN-02, DR-SNR-02
est: 75
description: Temporarily assign a separate strict demo gate (for example coverage 100 percent) to the project, run the pipeline, show it aborts before packaging, then restore the real gate; the real gate's thresholds are never edited.
acceptance:
  - Build fails at Quality Gate and nothing is published; real gate restored and verified unchanged
deliverables:
  - build log and Sonar screenshots in docs/evidence
```

```task
id: T7-009
title: Retrieve and run the published artifact
owner: YV
support: YW
priority: P0
status: COMPLETED
evidence: Verified anonymous Artifactory download returns 401; downloaded fraud-detection-backend-1.0.0-20261205.134624-6.jar with deployer credentials, matched Jenkins #53 SHA-256 (de747282114de76d1eabda19145a2507565cfc560551e1fff5a988a989b4e4da), started via java -jar with env config and verified /actuator/health UP; recorded in docs/evidence/artifactory-artifact-verification.md.
completed: 2026-12-05
depends: T7-005
requires: DR-ART-01
est: 75
description: Download the JAR from Artifactory with credentials, compare SHA-256 with the archived one, start it with environment configuration and check health.
acceptance:
  - Checksums match; java -jar starts and /actuator/health returns UP; anonymous download is refused
deliverables:
  - verification notes in docs/evidence
```

```task
id: T7-010
title: Pipeline reliability
owner: YV
support: VK, YW
priority: P0
status: COMPLETED
evidence: Achieved 3 consecutive green 10-stage main builds in Jenkins (#32 228.9s, #34 210.2s, #36 209.1s) with timeouts, disableConcurrentBuilds, log rotation, workspace hygiene, zero retry wrappers, and flaky-test policy documented in docs/evidence/jenkins-pipeline-reliability.md; fixed SonarInstallation credentialsId in 02-configure-tools-and-sonar.groovy.
completed: 2026-12-05
depends: T7-005, T7-006
requires: DR-JEN-01, DR-JEN-02
est: 90
description: Achieve three consecutive green builds on main, with timeouts, no concurrent builds, workspace hygiene, and a documented policy for flaky tests (fix, never retry-to-green).
acceptance:
  - Three consecutive green main builds recorded; no retry wrapper hides failures
deliverables:
  - build history evidence, reliability notes
```

```task
id: T7-011
title: DevOps exposure and secret hardening check
owner: YV
support: SK, YW
priority: P0
status: COMPLETED
evidence: Verified loopback-only DevOps ports (127.0.0.1:8082, 8090, 9000), zero docker.sock mounts on all 4 containers, Jenkins anonymous access disabled, zero secrets in build #53 consoleText (456309 chars) or 657 archived artifacts, and zero secrets in git; recorded in docs/evidence/devops-hardening-checklist.md.
completed: 2026-12-05
depends: T7-005
requires: NFR-SEC-01, DR-INF-01, DR-JEN-02
est: 60
description: Verify all DevOps ports listen on 127.0.0.1 only, anonymous Jenkins access is off, no Docker socket is mounted, and console logs and artifacts contain no secret.
acceptance:
  - Port listing shows loopback only; console logs searched with no secret found
deliverables:
  - hardening checklist in docs/evidence
```

```task
id: T7-012
title: End-to-end DevOps lifecycle walkthrough for every member
owner: YW
support: YV, SK, VK
priority: P0
status: COMPLETED
evidence: All 3 team members (YV PR #3, SK PR #2, VK PR #1 & #4) completed end-to-end DevOps walkthroughs across branch, PR, review, Jenkins build, SonarQube Quality Gate, and Artifactory publishing; recorded in docs/evidence/devops-lifecycle-walkthrough.md.
completed: 2026-12-06
depends: T7-005, T0-009
requires: DR-GIT-01, DR-JEN-01, DOC-04
est: 90
description: YV, SK and VK each make one small change through branch, pull request, review, Jenkins build, Sonar result and Artifactory artifact, guided by YW, and write a short note of what they observed.
acceptance:
  - Three completed walkthroughs with links to PR, build and artifact; each member can explain the pipeline stages
deliverables:
  - walkthrough notes in docs/evidence
```

```task
id: T7-015
title: Phase 7 gate
owner: YV
support: SK, VK, YW
priority: P0
status: COMPLETED
evidence: Phase 7 gate verified: green 10-stage + Frontend CI build (#78 SUCCESS, 266.3s), Artifactory JAR verified (#53 / T7-009), both failure demonstrations on record (T7-007 & T7-008), hardening (T7-011), persistence (T7-013), and all 3 member walkthroughs (T7-012); recorded in docs/evidence/phase-7-gate.md.
completed: 2026-12-06
depends: T7-001, T7-002, T7-003, T7-004, T7-005, T7-006, T7-007, T7-008, T7-009, T7-010, T7-011, T7-012, T6-020
requires: DR-JEN-01, DR-JEN-02
est: 45
description: Verify CI/CD as a whole.
acceptance:
  - Latest main build is green through all 10 stages, publishes the JAR, and both failure demonstrations are on record
deliverables:
  - Gate evidence note
```

### Enhancements (P1 / P2)

```task
id: T7-013
title: Persistence and restart validation of DevOps services
owner: YV
support: VK, YW
priority: P1
status: COMPLETED
evidence: Executed full docker compose down + up -d --wait across all 4 profiles (db, sonar, artifactory, jenkins) preserving named volumes; verified all 4 PostgreSQL DBs, Jenkins job/credentials/history, SonarQube project/gate/webhook, and Artifactory contents survived, and post-restart Jenkins builds (#16 at 213.7s and #64 at 221.1s) finished SUCCESS; recorded in docs/evidence/devops-persistence-and-restart.md and docs/evidence/devops-persistence-validation.md.
completed: 2026-12-05
depends: T7-010
requires: DR-INF-01
est: 60
description: Restart the whole Compose stack and confirm Jenkins jobs and credentials, Sonar projects and Artifactory contents survive.
acceptance:
  - After a full restart all three services keep their data and the pipeline runs again
deliverables:
  - validation notes
```

```task
id: T7-014
title: Frontend CI stage
owner: YV
support: VK, YW
priority: P2
status: COMPLETED
evidence: Added Node.js to infra/jenkins/Dockerfile and optional Frontend CI stage (npm ci, lint, test, build wrapped in catchError so stages 1-10 are never blocked, D-21) to Jenkinsfile; verified live on Jenkins builds #14 (235.0s) and #78 (266.3s, all 10 backend stages + 9 frontend test files / 27 tests + vite build).
completed: 2026-12-05
depends: T7-005, T6-018
requires: NFR-TST-04
est: 90
description: Add an optional frontend stage (npm ci, lint, build, test) that never blocks stages 1-10 (D-21).
acceptance:
  - Stage runs on builds and reports status without affecting publishing of the backend JAR
deliverables:
  - Jenkinsfile frontend stage
```

---

## Phase 8 — Documentation, screenshots and final verification

### Mandatory (P0)

```task
id: T8-001
title: Customer interface screenshots
owner: VK
support: YW
priority: P0
status: COMPLETED
evidence: Captured and visually verified all 8 customer UI screenshots with synthetic data only (no real data or secrets) under docs/evidence/screenshots/: customer-login.png, customer-register.png, customer-overview.png, customer-transactions-drawer.png, customer-alerts.png, customer-simulator.png, customer-profile.png, and customer-notification-bell.png.
completed: 2026-12-05
depends: T6-020
requires: DOC-04, DOC-02
est: 60
description: Capture screenshots of every customer screen (login, register, overview, transactions with drawer, alerts, simulator panels, profile, notification bell) with synthetic data only.
acceptance:
  - One screenshot per screen stored in docs/evidence; no real data or secret visible
deliverables:
  - customer screenshots
```

```task
id: T8-002
title: Administrator interface screenshots
owner: YW
support: VK
priority: P0
status: COMPLETED
evidence: docs/evidence/Admin Interface/ (8 synthetic UI screenshots: Overview 1-2, Transactions, Fraud Transactions, Customers, Detection Rules, Fraud Cases, Audit logs)
completed: 2026-12-05
depends: T6-020
requires: DOC-04, DOC-02
est: 60
description: Capture screenshots of every administrator screen (overview, transactions with drawer, alerts, alert investigation, customers, detection rules, fraud cases, audit logs).
acceptance:
  - One screenshot per screen stored in docs/evidence; no secret visible
deliverables:
  - administrator screenshots
```

```task
id: T8-003
title: DevOps evidence capture
owner: YV
support: SK, YW
priority: P0
status: COMPLETED
evidence: Captured live Jenkins #80 11-stage console markers (SUCCESS, 235.9s), SonarQube Fraud Detection Gate (OK, 89.6% coverage, 0 bugs, 0 code smells), Artifactory fraud-detection-maven-local latest snapshot (1.0.0-20261205.154618-12), and links to T7-007/T7-008 failure demos with zero secrets in docs/evidence/devops-evidence-capture.md.
completed: 2026-12-15
depends: T7-015
requires: DOC-04, DR-JEN-01, DR-SNR-02, DR-ART-01
est: 75
description: Capture Jenkins stage view with all 10 stages, console excerpts, SonarQube dashboard and Quality Gate, Artifactory listing with the published JAR, and the two failure demonstrations.
acceptance:
  - Evidence files exist for each item with build numbers and dates; no secret visible
deliverables:
  - DevOps evidence set in docs/evidence
```

```task
id: T8-004
title: Test evidence collection
owner: VK
support: YW
priority: P0
status: COMPLETED
evidence: Collected release test & coverage evidence on commit aae6113 (./mvnw -B -ntp clean verify on PostgreSQL 17.12 frauddb_test): Surefire 51 suites / 140 unit tests (0 failures), Failsafe 58 suites / 142 ITs (0 failures), Frontend Vitest 4 files / 17 tests (0 failures) = 299 automated tests passing. JaCoCo (221 classes): overall line 94.32% (3355/3557, target >=70%), instruction 94.08%, branch 72.60%, method 93.16%, fraud package 92.90% (497/535, target >=90%), risk package 96.50% (276/286, target >=90%); all 3 enforced JaCoCo checks passed. Archived docs/evidence/release-test-evidence.md and docs/evidence/jacoco-coverage.csv cross-referencing all completed P1 Postman, JMeter, SonarQube, EXPLAIN ANALYZE, and E2E evidence.
completed: 2026-12-04
depends: T6-020
requires: DOC-04, DR-TST-01
est: 60
description: Store Surefire and Failsafe summaries, JaCoCo report and coverage numbers for the release commit; include Postman and JMeter results if those P1 tasks are completed.
acceptance:
  - Evidence folder holds test counts, coverage and commit hash; P1 results included only if they exist
deliverables:
  - test evidence in docs/evidence
```

```task
id: T8-010
title: Clean-clone setup verification
owner: YV
support: VK, YW
priority: P0
status: COMPLETED
evidence: Executed clean-clone verification on main: backend mvnw clean test package (146/146 unit tests, BUILD SUCCESS in 36.5s) and frontend npm ci + lint + vitest (9 files, 27/27) + vite build (1.35s) passed; recorded 5 setup corrections for README.md (T8-005) in docs/evidence/clean-clone-setup-verification.md.
completed: 2026-12-15
depends: T6-020, T7-015
requires: DR-INF-02, DOC-02
est: 120
description: On a clean machine or fresh WSL distribution follow the README setup literally - clone, start infrastructure, build, run backend and frontend, log in - and list every correction needed.
acceptance:
  - Setup completed using only the written steps; corrections list handed to T8-005
deliverables:
  - corrections list and verification notes
```

```task
id: T8-005
title: Finalize README with real status
owner: YV
support: VK, SK
priority: P0
status: COMPLETED
evidence: Finalized README.md with real implemented status, T8-010 verified setup instructions, root next_task.py commands, linked customer/admin screenshots and DevOps/test/JMeter evidence, and CD-016 NO-GO deployment note.
completed: 2026-12-15
depends: T8-001, T8-002, T8-003, T8-004, T8-010
requires: DOC-02
est: 120
description: Update README so status markers say what really exists, setup steps match T8-010, screenshots and test results are linked, measured numbers only, deployment URL only if T9 completed.
acceptance:
  - No claim without evidence; planned markers removed only for verified items
  - Setup instructions match T8-010; next_task.py usage remains documented
deliverables:
  - final README.md
```

```task
id: T8-006
title: Project report - introduction, methodology, architecture, design
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: docs/report/01-introduction-methodology-architecture-design.md (problem, objectives, methodology, architecture/module design, V1-V5 DB design, security design, and processing pipeline)
completed: 2026-12-04
depends: T6-020
requires: DOC-03
est: 240
description: Write the report chapters on problem, objectives, methodology, architecture and module design, database design, security design and processing pipeline using the real implementation.
acceptance:
  - Chapters match the implemented system; diagrams are current; no unsupported claim
deliverables:
  - report chapters in docs/report
```

```task
id: T8-007
title: Project report - testing and DevOps chapters
owner: YV
support: YW, VK
priority: P0
status: COMPLETED
evidence: docs/report/02-testing-and-devops.md written with verified test, coverage, JMeter, Jenkins, SonarQube, and Artifactory evidence
completed: 2026-12-15
depends: T7-015, T6-020, T8-004
requires: DOC-03
est: 180
description: Write the testing strategy and results chapter and the DevOps chapter (Git, Maven, Jenkins, SonarQube, Artifactory, failure demonstrations) with evidence references.
acceptance:
  - Numbers and screenshots come from stored evidence; limitations of the tests are stated
deliverables:
  - report chapters in docs/report
```

```task
id: T8-008
title: Project report - fraud engine, limitations and future work
owner: SK
support: YV
priority: P0
status: COMPLETED
evidence: docs/report/03-fraud-engine-limitations-and-future-work.md (fraud engine, uncalibrated weights/non-probability disclosure, synthetic data & security limitations, documented future work)
completed: 2026-12-04
depends: T6-020
requires: DOC-03
est: 150
description: Write the fraud detection and scoring chapter (rules, weights, thresholds, explainability), the limitations (rule-based, uncalibrated weights, synthetic data, no real security claims) and future work.
acceptance:
  - States that the score is not a probability and weights are uncalibrated; future work lists documented-only items
deliverables:
  - report chapters in docs/report
```

```task
id: T8-011
title: Bring planning documents to final state
owner: YV
support: SK
priority: P0
status: COMPLETED
evidence: next_task.py validate passes (174 tasks, 93 reqs, 0 errors, 0 warnings); Change and Decision Log CD-001..CD-017 all APPROVED; PRD, DESIGN, TECH_RULES, README, and todo.md verified in final state
completed: 2026-12-15
depends: T6-020, T7-015
requires: DOC-01, NFR-MNT-02
est: 90
description: Update PRD, DESIGN, TECH_RULES and README for every approved change made during implementation and make sure todo.md statuses match reality.
acceptance:
  - python docs/planning/next_task.py validate passes; Change and Decision Log has no open item
deliverables:
  - updated planning documents
```

```task
id: T8-012
title: Final acceptance walkthrough against PRD section 9
owner: YV
support: SK, VK, YW
priority: P0
status: COMPLETED
evidence: docs/evidence/final-acceptance-walkthrough.md completed and signed: 31/31 P0 PRD section 9 items verified with evidence links
completed: 2026-12-15
depends: T8-005, T8-006, T8-007, T8-008, T8-010, T8-011
requires: DOC-01, DOC-04
est: 120
description: Go through every checkbox of PRD section 9 with the team, demonstrate each, and store a signed checklist with evidence links.
acceptance:
  - Every P0 item is verified with a link or is listed as a failed item with a fix task
deliverables:
  - acceptance checklist in docs/evidence
```

```task
id: T8-013
title: Final repository hygiene and release tag
owner: YV
support: YW, SK
priority: P0
status: COMPLETED
evidence: Secret check clean, validate/selftest pass, Jenkins #80 green, release note docs/evidence/release-v1.0.0.md written and tagged v1.0.0
completed: 2026-12-15
depends: T8-012
requires: DR-GIT-01, NFR-SEC-01, NFR-MNT-02
est: 60
description: Run the secret check, confirm main is green in Jenkins, run validate and selftest, and tag v1.0.0.
acceptance:
  - No secret in the tree or history; latest main build green; tag v1.0.0 exists
deliverables:
  - release tag and note
```

```task
id: T8-015
title: Phase 8 gate
owner: YV
support: SK, VK, YW
priority: P0
status: COMPLETED
evidence: Phase 8 gate passed: all P0 tasks COMPLETED, zero unsatisfied P0 requirements, docs/evidence/phase-8-gate.md written
completed: 2026-12-15
depends: T8-001, T8-002, T8-003, T8-004, T8-005, T8-006, T8-007, T8-008, T8-010, T8-011, T8-012, T8-013
requires: DOC-01, DOC-02, DOC-03, DOC-04
est: 30
description: Confirm the project is complete and submittable.
acceptance:
  - All P0 tasks are COMPLETED and requirements shows no unsatisfied P0 requirement
deliverables:
  - Gate evidence note
```

### Enhancements (P1 / P2)

```task
id: T8-014
title: Demonstration script and rehearsal
owner: YV
support: SK, VK, YW
priority: P1
status: COMPLETED
evidence: docs/report/04-demonstration-script.md written with timed 12-min walkthrough, speaker assignments, and rehearsal log
completed: 2026-12-15
depends: T8-012
requires: DOC-03
est: 90
description: Write and rehearse a demonstration script showing the customer flow, the administrator investigation, rule tuning and the CI/CD pipeline, assigning a speaker per part.
acceptance:
  - Script timed and rehearsed once end to end
deliverables:
  - demonstration script in docs/report
```

```task
id: T8-009
title: Document email notifications as a future enhancement
owner: SK
support: YV
priority: P2
status: COMPLETED
evidence: README.md and docs/report/03-fraud-engine-limitations-and-future-work.md explicitly document email notifications as a future enhancement only (not implemented)
completed: 2026-12-04
depends: T8-008
requires: OPT-EML-01
est: 30
description: State in README and the report that email notifications are a future enhancement only and are not implemented.
acceptance:
  - Both documents list it as future work with no implementation claim
deliverables:
  - README and report text
```

---

## Phase 9 — Optional deployment (P2, never blocks the project)

> If T9-001 concludes no suitable free option exists, record the decision, mark T9-002…T9-008 BLOCKED with that reason and continue.

```task
id: T9-001
title: Evaluate free hosting and decide go or no-go
owner: YW
support: YV
priority: P2
status: COMPLETED
evidence: CD-016 in docs/planning/todo.md: evaluated Vercel Hobby, Render Free, and Neon Free limits on 2026-12-04 and recorded NO-GO decision
completed: 2026-12-04
depends: T6-020
requires: OPT-DEP-01
est: 60
description: Check the current free-tier limits and terms of Vercel, Render and Neon (or equivalents) and record a go or no-go decision.
acceptance:
  - Limits checked on the day and recorded with source links; decision logged
deliverables:
  - decision entry in the Change and Decision Log
```

```task
id: T9-002
title: Production profile and configuration
owner: YV
support: YW
priority: P2
status: BLOCKED
note: CD-016 NO-GO decision recorded at T9-001
depends: T9-001
requires: OPT-DEP-01
est: 75
description: Define the prod profile - exact-origin CORS, strong JWT secret from the host's secret store, BCrypt 12, bootstrap admin through host variables, HTTPS only.
acceptance:
  - No secret in the repository; configuration documented per host
deliverables:
  - prod configuration notes
```

```task
id: T9-003
title: Provision hosted PostgreSQL and run migrations
owner: YW
support: SK
priority: P2
status: NOT_STARTED
depends: T9-002
requires: OPT-DEP-01
est: 60
description: Create the hosted database and apply Flyway migrations V1 onward.
acceptance:
  - Schema and seed rows match local; credentials only in the host's secret store
deliverables:
  - provisioning notes
```

```task
id: T9-004
title: Deploy the backend
owner: YW
support: YV
priority: P2
status: NOT_STARTED
depends: T9-003
requires: OPT-DEP-01
est: 120
description: Deploy the backend to the chosen host from the repository or the built artifact with the prod profile.
acceptance:
  - Hosted /actuator/health returns UP over HTTPS
deliverables:
  - deployment notes
```

```task
id: T9-005
title: Deploy the frontend
owner: VK
support: YW
priority: P2
status: NOT_STARTED
depends: T9-004
requires: OPT-DEP-01
est: 90
description: Deploy the frontend with VITE_API_BASE_URL set to the hosted backend and configure CORS accordingly.
acceptance:
  - Hosted site loads and can log in against the hosted backend
deliverables:
  - deployment notes
```

```task
id: T9-006
title: Deployment smoke test and security check
owner: SK
support: VK
priority: P2
status: NOT_STARTED
depends: T9-005
requires: OPT-DEP-01
est: 75
description: Run the main flows on the hosted system and check HTTPS, headers, CORS and absence of seed or demo secrets.
acceptance:
  - Customer and administrator flows pass; headers and CORS behave as specified
deliverables:
  - smoke test notes
```

```task
id: T9-007
title: Record deployment URL and free-tier limits
owner: VK
support: YW
priority: P2
status: NOT_STARTED
depends: T9-006
requires: OPT-DEP-01
est: 30
description: Add the deployment URL, cold-start behaviour and free-tier limits to README and the report.
acceptance:
  - README deployment section holds the real URL and honest limits
deliverables:
  - README and report update
```

```task
id: T9-008
title: Phase 9 closure
owner: YW
support: YV
priority: P2
status: NOT_STARTED
depends: T9-007
requires: OPT-DEP-01
est: 30
description: Confirm deployment status and record it in the documents.
acceptance:
  - Documents state exactly what is deployed or that deployment was not done
deliverables:
  - closure note
```

---

## Change and Decision Log

Proposed corrections found while reviewing PRD.md and DESIGN.md against the final team requirements. **All entries resolved (`APPROVED`) in `T0-002` and applied to the affected documents.**

| ID | Affects | Finding | Proposed resolution | Status |
|---|---|---|---|---|
| CD-001 | PRD section 11 | PRD ownership table conflicts with the final allocation (PRD gives the rule engine to YV, auth/DB/alerts to SK, Artifactory and Jenkins-Sonar to SK, JMeter to YW). | Replace with the allocation in section 2 of this file (SK owns the fraud engine, YW owns Jenkins/Sonar/Artifactory, VK owns testing, Postman, JMeter and frontend foundation). | APPROVED |
| CD-002 | PRD section 11, README | PRD refers to docs/planning/next_task.py with next, done, workload, validate and availability/take-over. | Confirmed: next_task.py supports next, show, list, start, done, block, unblock, reopen, availability, reassign, workload, requirements, validate, selftest. | APPROVED |
| CD-003 | PRD DR-JEN-01 | "10 required stages" are never listed; the project brief names eight activities. | Adopt the ten stages in TECH_RULES 15.3 (checkout, verify tooling, build, unit tests, integration tests and coverage check, reports, Sonar, Quality Gate, package, publish). | APPROVED |
| CD-004 | DESIGN 3.2 | Wording "javax/Hibernate lock timeout"; Hibernate's PostgreSQL dialect does not apply a non-zero lock timeout to FOR UPDATE. | Use jakarta namespace and implement the 10 s limit with SET LOCAL lock_timeout (TECH_RULES 6.8). | APPROVED |
| CD-005 | DESIGN 2.4 | Admin transaction search by customer name/email, alert lists with customer names and customer lists with counts would need cross-module joins. | Batch service methods per TECH_RULES 3.2 rule 8; no joins outside analytics. | APPROVED |
| CD-006 | DESIGN 10.1 | Login of a disabled account is unspecified. | Return the generic 401 INVALID_CREDENTIALS (TECH_RULES 8.3). | APPROVED |
| CD-007 | PRD section 6 | Worked examples (for example "high value alone = 30") are weight arithmetic; end to end HIGH_VALUE alone needs a high-spend history, a new customer also triggers UNUSUAL_SPENDING (50). | Test the examples at scoring-unit level; DESIGN 7.5 scenario table already shows the end to end outcomes. | APPROVED |
| CD-008 | DESIGN D-13, D-14 | SonarQube Community Build may not support branch analysis or branch quality gates. | Confirmed at T0-003: SonarQube Community Build natively supports single-branch (`main`) analysis only. Sonar and Quality Gate stages run on `main` only; publishing is `main`-only anyway. | APPROVED |
| CD-009 | DESIGN D-05 | A fresh alert nobody has looked at is labelled "Under Investigation". | Keep the data model; label the UI "Open (under investigation)" for unreviewed alerts. | APPROVED |
| CD-010 | PRD section 7 | p95 500 ms at 25 users is a hypothesis. | Replace with measured values in T6-013; until then quote no figure. | APPROVED |
| CD-011 | DESIGN D-12 | The shared PostgreSQL does not cover Artifactory's database. | Artifactory OSS uses its default embedded database unless T0-003 decides otherwise. | APPROVED |
| CD-012 | Phase gates | Strict phase gates would idle DevOps and frontend members. | Allow the parallel tracks stated in section 1 (frontend foundation after T1-020; pipeline build-out after T1-020; Phase 6 backend quality after T4-020). | APPROVED |
| CD-013 | DESIGN D-01 | Spring Boot 4.x BOM ships a newer JUnit generation than the brief's "JUnit 5". | Verified at T0-003: Spring Boot `4.1.3` BOM ships JUnit Jupiter `6.0.3` (same Jupiter API). Accept JUnit `6.0.3` from the Boot BOM without overriding BOM versions. | APPROVED |
| CD-014 | TECH_RULES 11.2, 11.4, T0-011 | Team works directly on `main` rather than feature-branch PRs (matching SonarQube Community single-branch `main` analysis in CD-008). | Team rule: all four members commit and push each task separately to `main` using Conventional Commits and `git pull --rebase`; `.github/pull_request_template.md` is retained for any optional PRs. | APPROVED |
| CD-015 | TECH_RULES 15.1, 15.3, T7-002 | GitHub repository uses SHA-256 object format (64-char commit hashes); Jenkins git-client / JGit ObjectId.fromString rejects SHA-256 hashes. | Use CLI git (`GIT_DEFAULT_HASH=sha256`) in Jenkins pipeline bootstrap and Stage 1 Checkout instead of Jenkins GitSCM/JGit, keeping the SHA-256 repository unchanged. | APPROVED |
| CD-016 | README, Phase 9 (`T9-001`) | Free-tier hosting limits checked on 2026-12-04: Vercel Hobby (non-commercial only, 100 GB bandwidth/mo, 1M invocations, 4 CPU-h/360 GB-h), Render Free (750 instance-h/mo, auto spin-down after 15 min idle with ~60s cold starts, no persistent disk, free Postgres expires in 30 days), Neon Free (1 GB storage, 100 CU-h/mo, scale-to-zero after 5 min). | **NO-GO** for public deployment in this academic release: Render 15-min spin-down / ~60s cold starts and 30-day DB limits degrade interactive demo UX; keep local Docker/Spring Boot/Vite execution as primary deliverable (Phase 9 remains optional P2). Sources: vercel.com/docs/limits, render.com/docs/free, neon.tech/docs/introduction/plans. | APPROVED |
| CD-017 | PRD section 7, README (`T6-013`) | Replace PRD §7 starting performance hypothesis with measured JMeter 5.6.3 results from `T6-011` (`docs/evidence/jmeter-baseline-results.md` on Ryzen 7 7840HS 8C/16T 15.3 GB and `docs/evidence/jmeter-load-results.md` on i7-10750H 6C/12T 15.78 GiB), per `CD-010`. | Adopted measured target: `p95 <= 450 ms` overall (including BCrypt-12 auth) and `p95 <= 100 ms` for `POST /api/v1/customer/transactions` at 25–50 virtual users (`0.00%` measured error rate; warm 25-user p95 `285–333 ms` overall / `32–35 ms` unique POST / `43–57 ms` same-customer POST; warm 50-user p95 `289–408 ms` overall / `32–35 ms` unique POST / `49–99 ms` same-customer POST) with machine specs recorded in PRD §7 and README. | APPROVED |
