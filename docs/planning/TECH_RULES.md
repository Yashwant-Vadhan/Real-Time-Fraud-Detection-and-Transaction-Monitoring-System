# TECH_RULES — Technical Implementation Constitution

| | |
|---|---|
| **Version** | 1.0 (planning baseline) · 2026-12-04 |
| **Binds** | Every contributor and Antigravity (AI coding agent) |
| **Depends on** | [PRD.md](PRD.md) (what) · [DESIGN.md](DESIGN.md) (structure, schema, contracts) |
| **Companions** | [todo.md](todo.md) (order of work) · [next_task.py](next_task.py) · [../../README.md](../../README.md) |
| **Status** | Planning complete. No application code exists yet. |

---

## 1. Authority and conventions

1. **Order of authority:** original project specification → `PRD.md` → `DESIGN.md` → this file → `todo.md` → `README.md`. If two disagree, the higher one wins and the lower one must be corrected.
2. **Keywords:** **MUST / MUST NOT** are mandatory; **SHOULD** needs a written reason to skip; **MAY** is optional.
3. **No guessing.** If a rule here, in DESIGN or in PRD is missing, ambiguous or wrong, do **not** improvise: add an entry to the *Change & Decision Log* at the end of `todo.md`, continue with unaffected tasks and let the team decide.
4. **No new technology.** Only technologies in §2 are approved. Adding a library, framework, service or build plugin requires a logged decision.
5. **Honest claims.** Code, UI text, documents and commit messages MUST NOT claim a feature, test, pipeline run or deployment that does not exist, call the risk score a probability, claim ML/AI detection, claim validated accuracy, claim production-grade banking security, or quote performance numbers that are not backed by a stored JMeter result.
6. **Scope.** Only simulated transactions. No real payment gateway, card number, UPI id or credential is ever stored, logged or processed (NFR-SEC-04).
7. Priorities: **P0** mandatory, **P1** important, **P2** optional (PRD §0). P2 work MUST NOT delay P0/P1 work.

---

## 2. Approved technology stack and versions

Versions below are the **planning baseline**. Task `T0-003` verifies availability and compatibility, pins exact versions here and in §13, and records any change in the Decision Log. After `T0-003`, the "Pinned" column is authoritative.

| Layer | Technology | Baseline | Pinned (set at T0-003) | Notes |
|---|---|---|---|---|
| Language/runtime | Java (Temurin) | **21 LTS** | `21.0.13.1+2-LTS` | Records, switch expressions and pattern matching allowed (host JDK 21 install tracked for `T0-009` / Phase 1) |
| Backend framework | Spring Boot | **4.1.x** (D-01) | `4.1.3` | Spring Framework, Spring Security (`7.1.3`), Hibernate (`7.4.15.Final`), Jackson, Flyway (`12.4.0`), Hikari versions come from the Boot BOM; never override without a logged reason |
| Persistence | Spring Data JPA / Hibernate | BOM | `7.4.15.Final` (BOM) | PostgreSQL dialect; `postgresql` JDBC `42.7.14` (BOM) |
| Security | Spring Security + OAuth2 Resource Server (Nimbus JOSE) | BOM | `7.1.3` (BOM) | JWT HS256 (D-03) |
| Database | PostgreSQL | **17** | `17.12` (`postgres:17.12`) | Dev, test and prod; no H2 or other in-memory DB |
| Migrations | Flyway (+ `flyway-database-postgresql`) | BOM | `12.4.0` (BOM) | SQL files only |
| Build | Maven via **Maven Wrapper** | 3.9.x | `3.9.16` | `./mvnw` always; never a system Maven |
| Unit tests | JUnit Jupiter ("JUnit 5") + AssertJ | 5.x | `6.0.3` (BOM, D-01) | Spring Boot `4.1.3` BOM ships JUnit Jupiter `6.0.3` (same Jupiter API); accepted per D-01 / CD-013 without overriding the BOM |
| Mocking | Mockito | BOM | `5.23.0` (BOM) | |
| Coverage | JaCoCo | ≥ 0.8.12 | `0.8.16` | |
| Static analysis | SonarQube (Community Build) + SonarScanner for Maven | latest LTA/stable | `sonarqube:26.11.0.134175-community` / `sonar-maven-plugin:5.9.0.7382` | Single-branch (`main`) analysis only in Community Build (CD-008 confirmed) |
| Artifact repo | JFrog Artifactory **OSS** | verify (D-22) | `releases-docker.jfrog.io/jfrog/artifactory-oss@sha256:37206853fd53d65afe3b1761ae1d1b23bb90e4ac93bd817d95f6b40eded3f173` | Registry manifest verified anonymously (`v2/tags/list` requires auth, manifest inspect/pull works); no D-22 fallback needed |
| CI | Jenkins LTS (JDK 21 image) | latest LTS | `jenkins/jenkins:2.580.3-lts-jdk21` | Declarative pipeline |
| Containers | Docker Desktop + WSL2, Docker Compose v2 | current | Docker Engine `29.10.1` (CLI `29.9.2`) | Local only |
| Frontend runtime | Node.js | current Active LTS | `24.12.0` (`npm 11.6.2`) | |
| Frontend | React 19, TypeScript (strict), Vite | current | `react 19.3.1`, `typescript 7.0.2`, `vite 8.4.1` | D-02 |
| Frontend libs | React Router, TanStack Query, Axios, Tailwind CSS, Recharts, lucide-react | current | `react-router-dom 7.18.7`, `@tanstack/react-query 5.108.4`, `axios 1.22.0`, `tailwindcss 4.3.5`, `recharts 3.11.3`, `lucide-react 1.87.0` | No other UI library without approval |
| Frontend tests (P2) | Vitest + React Testing Library | current | `vitest 5.1.2`, `@testing-library/react 16.3.3` | |
| API testing (P1) | Postman | current | `11.70.6` (verified at `T0-012`) | Collection stored in repo |
| Performance (P1) | Apache JMeter | 5.6.x | `5.6.3` (non-GUI verified at `T0-012`) | Plans stored in repo |

**Backend dependencies allowed (Maven):** `spring-boot-starter-web`, `-validation`, `-data-jpa`, `-security`, `-oauth2-resource-server`, `-actuator`, `-test`, `spring-security-test`, `postgresql`, `flyway-core`, `flyway-database-postgresql`. **Not allowed without a decision:** Lombok, MapStruct, ArchUnit, Testcontainers, H2, springdoc/Swagger, Kafka/RabbitMQ, Redis, any ML library, any email library.

---

## 3. Architecture and module boundaries

### 3.1 Style
**Modular monolith**, one deployable Spring Boot JAR, one PostgreSQL schema. **Not microservices.** Layered inside each module: `controller → service → repository`, plus `domain` and `dto` (DESIGN §2.3). Modules and their tables are fixed by DESIGN §2.2: `auth, customer, transaction, simulation, fraud, risk, alert, investigation, analytics, audit, notification, common`.

### 3.2 Dependency rules (DESIGN §2.4 is normative; additions marked ★)
1. `controller → service → repository` within a module. Controllers MUST NOT call repositories and MUST contain no business logic.
2. A module MAY call another module only through its **`service` classes** or **published ports**. It MUST NOT import another module's repository, entity or `domain` internals.
3. `fraud` MUST NOT import `transaction`. It declares `TransactionHistoryPort`; `transaction.service.JpaTransactionHistoryAdapter` implements it.
4. Screening call direction: `transaction → risk → fraud`; then `transaction → alert → notification`; `investigation → alert`; `simulation → transaction`.
5. `analytics` owns a read-only query repository that MAY aggregate across tables. It MUST NEVER write.
6. ★ **Cross-module references are plain UUID columns/fields.** No JPA relationship (`@ManyToOne`, `@OneToMany`) may cross a module boundary.
7. ★ **Cross-module data enters through DTO/command records or IDs**, never through another module's entity.
8. ★ **No cross-module SQL joins** outside `analytics`. When one module needs another module's data (customer name on an alert list, customer name/email search on admin transactions, `transactionCount`/`alertCount` on the customer list), it calls a **batch service method** on the owning module: e.g. `CustomerQueryService.findNamesByIds(Set<UUID>)`, `CustomerQueryService.findIdsByNameOrEmail(String q, int limit=200)`, `TransactionQueryService.countByCustomerIds(...)`, `AlertQueryService.countByCustomerIds(...)`. Never loop one call per row.
9. ★ `common` MUST NOT depend on any other module. No package cycles between modules.
10. ★ Anything not meant for other modules SHOULD be package-private.
11. DTO records are the only types crossing the controller boundary; entities are never serialized.
12. Module boundary review is a P0 task (`T6-016`) and part of every phase gate.

### 3.3 Temporary stub rule
`NoOpRiskEvaluator` (DESIGN §3.3) exists only between `T2-003` and `T3-012`, is annotated `// TEMPORARY`, and `T3-012` MUST delete it and its port. It is never described as detection.

---

## 4. Backend coding conventions

**Layout:** `com.frauddetection.<module>.{controller,service,repository,domain,dto}`; `common` as DESIGN §2.2.

**Naming:** `*Controller`, `*Service` (commands) / `*QueryService` (reads for other modules), `*Repository`, `*Request`/`*Response` records, `*Mapper` (static, hand-written), `*Exception`, tests `*Test` (unit) and `*IT` (integration).

**Rules**
1. **Constructor injection only.** No field `@Autowired`. No static state, no service locators.
2. **No Lombok.** Use records for DTOs/value objects and explicit code for entities.
3. **Entities:** `@Entity` with protected no-arg constructor, application-assigned `UUID` id (`UUID.randomUUID()`), `@Enumerated(EnumType.STRING)`, `@Version` only where DESIGN says, `equals/hashCode` on id only, no business logic that needs other modules, no `FetchType.EAGER`. JSON columns use `@JdbcTypeCode(SqlTypes.JSON)` with typed records, never raw `Map` in public APIs.
4. **Money:** `BigDecimal`, scale 2, `RoundingMode.HALF_UP`; never `double/float`. Comparisons with `compareTo`, never `equals`.
5. **Time:** inject `java.time.Clock` (bean in `common`); store/return `Instant` in UTC. `Instant.now()`, `LocalDateTime.now()`, `System.currentTimeMillis()` are forbidden in `src/main`.
6. **Text normalization:** one shared utility (trim → lower-case with `Locale.ROOT` → collapse internal whitespace) used for `merchant_normalized`, `location_normalized` and all comparisons.
7. **Transactions:** `@Transactional` on **service** methods only; query-only methods use `readOnly = true`. The screening pipeline is one transaction (DESIGN §3.1). Never call a `@Transactional` method on `this`.
8. **Configuration:** all limits, windows and bounds come from `@ConfigurationProperties` classes (`@Validated`) or the rule-configuration tables — no magic numbers in logic.
9. **Exceptions:** throw `ApiException(ErrorCode, message, details)`; never return `null` for "not found" (use `Optional` internally, translate to `NOT_FOUND`). Never `catch (Exception)` except in the global handler, the auto-simulation tick and Spring boundaries; never swallow an exception silently.
10. **Controllers:** `@RestController`, `@Valid @RequestBody`, return DTOs, set status explicitly where not 200. Path variables are `UUID` typed.
11. **Size limits (Sonar-aligned):** method ≤ 40 lines, cognitive complexity ≤ 15, class ≤ 400 lines, ≤ 5 constructor parameters (otherwise group collaborators).
12. **Comments:** explain *why*, not *what*. Public service methods get a one-line Javadoc stating the contract. No commented-out code, no TODO without a task ID.
13. **Formatting:** `.editorconfig` (UTF-8, LF, 4-space Java indent); imports not wildcarded; no unused code.

---

## 5. Frontend coding conventions

1. **Structure** exactly as DESIGN §11.1 (`api/ auth/ components/ui|charts layouts/ pages/auth|customer|admin hooks/ types/ utils/ styles/`).
2. **TypeScript strict**; `any` is forbidden (`unknown` + narrowing). Types in `types/` mirror backend DTOs one-to-one (camelCase, enums as string unions).
3. **Function components + hooks only.** One component per file, `PascalCase.tsx`; hooks `useXxx.ts`; utilities `camelCase.ts`.
4. **Server state only through TanStack Query**; no Redux/Zustand. Local UI state with `useState`/`useReducer`. Auth state in `AuthContext`.
5. **HTTP only in `api/`** via one Axios instance: base URL from `VITE_API_BASE_URL`, `Authorization: Bearer` interceptor, 401 → clear token + redirect to `/login`, errors parsed from RFC 7807 into `ApiProblem`. Pages never call Axios directly.
6. **Token** in `sessionStorage` (D-03); never `localStorage`, never logged, never put in a URL.
7. **Forms:** controlled inputs; client validation mirrors server rules for fast feedback; the **server is authoritative** — render `errors[]` field messages inline.
8. **Every data screen** has loading (skeleton), empty and error (with Retry) states; mutations show a toast and disable the trigger while pending (DESIGN §11.4).
9. **Design system:** tokens in `styles/tokens.css`; Tailwind utilities only (no inline `style` except computed chart sizes); colors, type scale, spacing, breakpoints and badge rules exactly as DESIGN §11.3. Status and risk MUST show **text + icon**, never color alone.
10. **Accessibility (WCAG 2.1 AA):** labels for every input, `aria-invalid`/`aria-describedby` on errors, visible focus, keyboard-operable tables/modals (focus trap, Esc), `aria-live="polite"` toasts, text summaries for charts, `prefers-reduced-motion` honored.
11. **Risk wording (FR-RSK-05):** the number is always labelled "Risk score (rule-based indicator)" with tooltip "Not a probability of fraud". The words "probability", "AI-powered", "ML" and "accuracy" MUST NOT appear in UI copy.
12. **Money/date formatting** only through `utils/format.ts` (`Intl` `en-IN`, INR; dates shown in local time, sent as ISO instants).
13. **Safety:** no `dangerouslySetInnerHTML`; render server text as text. Customer screens MUST NOT request or render admin-only fields (DESIGN §4.4).
14. **Quality:** ESLint + Prettier configured; `npm run lint`, `npm run build` (type-check included) MUST pass before every frontend PR; no `console.log` in committed code.
15. **Tests (P2):** Vitest + React Testing Library for UI primitives, auth routing, forms and badges.

---

## 6. Database conventions

1. **Flyway only.** `spring.jpa.hibernate.ddl-auto=validate` in every profile; Hibernate never creates or alters schema. Entities MUST match tables exactly.
2. **Migrations** live in `database/migrations/` (D-11), are copied into the JAR as `db/migration` by Maven resources, and are named `V<n>__<snake_case_description>.sql`. V1–V5 are fixed by DESIGN §5.3; later changes are `V6+`. **Never edit an applied migration.** No `flyway clean` outside a developer's own throw-away database.
3. **Schema** is exactly DESIGN §5.2 (columns, types, `CHECK`s, uniques, FKs, indexes). Seed data (V3) MUST equal PRD Appendix A.
4. **Naming:** tables plural `snake_case`; columns `snake_case`; PK `id`; FK `<entity>_id`; indexes `idx_<table>_<cols>`; booleans `enabled`/`is_read`; enums stored as `varchar` + `CHECK`.
5. **Types:** `uuid` ids generated by the application; `numeric(12,2)` money; `timestamptz` for all instants; `jsonb` for `triggered_rules`, `config_snapshot`, `params`, `details`.
6. **Entity relationships** follow the ER diagram in DESIGN §5.1. Foreign keys exist in the database for integrity; across modules they are mapped as UUID fields only (§3.2 rule 6).
7. **Immutability:** `risk_assessments`, `investigation_notes`, `investigation_status_history` and `audit_logs` are append-only: no `UPDATE`/`DELETE` code path, no endpoint, no repository method that modifies rows.
8. **Transactions and locking:** default isolation (READ COMMITTED). The per-customer `PESSIMISTIC_WRITE` lock (DESIGN §3.1 step 1) MUST be the **first** statement of the screening transaction. ★ Because Hibernate's PostgreSQL dialect does not apply a non-zero `jakarta.persistence.lock.timeout` to `FOR UPDATE`, set the timeout with `SET LOCAL lock_timeout = '10s'` (native statement, same transaction, before the lock). A lock-timeout failure maps to 503 `PROCESSING_BUSY`. Only one row lock is ever taken per transaction, so deadlocks cannot occur by design.
9. **Queries:** no `SELECT *`; no unbounded result sets (history queries are bounded by window **and** limit); list endpoints use `Pageable` (max 100) with a **whitelisted** sort; avoid N+1 (use DTO projections or `@EntityGraph`, verify with query logging in a test); native SQL only inside `analytics` and where JPQL cannot express it.
10. **Indexes** are those in DESIGN §5.2; changes only via a new migration after `EXPLAIN` evidence (`T6-014`/`T6-017`).
11. **Databases:** `frauddb` (app), `frauddb_test` (integration tests), `sonarqube` — separate databases and roles on one PostgreSQL container (D-12).

---

## 7. REST API conventions and error handling

1. Base path `/api/v1`; JSON UTF-8; `camelCase`; enums `UPPER_SNAKE`; instants ISO-8601 UTC; money as JSON numbers with 2 decimals; ids UUID. **Endpoints, payloads and codes are exactly DESIGN §10** — no extra endpoints, fields or codes without a logged decision.
2. **Verbs/status:** `GET` 200; `POST` create → **201**; `POST` actions → 200/202/204 as in DESIGN §10; `PUT` full update of config; `PATCH` for the customer status. A **blocked** transaction is still a successful creation: `POST /customer/transactions` returns **201** with `status: BLOCKED` (not a 4xx).
3. **Validation** (DESIGN §10, PRD §5): Jakarta annotations on request records + service-level invariants; unknown JSON properties are **ignored** (so a client-supplied `role`, `customerId`, `timestamp` or `status` has no effect); malformed JSON → 400 `MALFORMED_REQUEST`.
4. **Errors** are always RFC 7807 `application/problem+json` with `type, title, status, code, detail, instance, timestamp, requestId, errors[]`. `ErrorCode` is a single enum containing exactly the codes in DESIGN §10.1. A 500 body never contains a stack trace, SQL or class names.
5. **Pagination/sort/filter:** `page` (0-based), `size` (default 20, max 100, larger → 400), `sort=field,asc|desc` from a per-endpoint whitelist, `from`/`to` inclusive ISO instants. Response is `PageResponse` (`content,page,size,totalElements,totalPages`). Default order newest first.
6. **Ownership:** customer endpoints take the customer from the token (`CurrentCustomerProvider`); the client never sends `customerId`. A resource owned by someone else → 404 `NOT_FOUND`.
7. **Role views:** customer and admin responses differ per DESIGN §4.4; mapping happens in dedicated mappers so admin-only fields cannot leak by serialization accident.
8. **Null handling:** documented nullable fields are serialized as `null` (not omitted).
9. **Headers:** `X-Request-Id` accepted or generated on every request, echoed in the response and in `requestId` of errors.
10. **Health:** only `GET /actuator/health` (status only, `show-details=never`); no other actuator endpoint is exposed.
11. **No API versioning beyond `/v1`, no HATEOAS, no OpenAPI generator** (documentation is the Postman collection and DESIGN §10).

---

## 8. Authentication, authorization and security

1. **Passwords:** BCrypt, strength from `app.security.bcrypt-strength` (12 default/prod, **4 in `test`** only). Policy: ≥ 8 chars, ≥ 1 letter, ≥ 1 digit, ≤ 72 **bytes** (UTF-8). Hashes and passwords are never logged, returned, audited or placed in exceptions.
2. **JWT:** HS256 via Spring Security OAuth2 Resource Server; claims `iss=fraud-detection-system`, `sub=<user id>`, `role`, `iat`, `exp` (60 min, no refresh token). Secret from `APP_JWT_SECRET`, **≥ 32 bytes, startup fails otherwise**, no default value anywhere in the repo.
3. **Per-request user reload** in the `JwtAuthenticationConverter`: a disabled or deleted user is rejected immediately (FR-AUTH-06). ★ A disabled user attempting to log in gets the same 401 `INVALID_CREDENTIALS` as a wrong password.
4. **Login:** unknown email and wrong password produce an identical 401; the unknown-email path still performs a dummy BCrypt comparison to equalize timing. P1 throttling: 5 consecutive failures → 15-minute lock (429 `ACCOUNT_LOCKED`) stored in `users.failed_login_attempts/locked_until`.
5. **Authorization:** the route table in DESIGN §4.2 is enforced in the single `SecurityFilterChain`; roles `CUSTOMER`/`ADMIN` only. `@PreAuthorize` MAY add a second layer but never replaces the route table. **Authorization is always server-side**; hiding a button is not security.
6. **Registration** always creates `CUSTOMER`; no code path accepts a role from the client. **Admins** exist only through `AdminBootstrapRunner` (environment variables, only when no admin exists, password never logged).
7. **Stateless:** no HTTP session, CSRF disabled (bearer tokens, no cookies). `logout` is client-side token discard.
8. **CORS:** exact origins from `APP_CORS_ALLOWED_ORIGINS`; never `*`; allowed headers `Authorization, Content-Type, X-Request-Id`.
9. **Headers:** `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Cache-Control: no-store` on API responses, HSTS only when served over HTTPS (public deployment).
10. **Secrets:** only via environment variables (local `.env`, git-ignored) and Jenkins Credentials. `.env.example` contains placeholders only. No secret, token, key, password or real credential in Git history, logs, test fixtures, screenshots or documents. Each secret is generated randomly (e.g. `openssl rand -base64 48`).
11. **Input safety:** all SQL via JPA parameters (never string concatenation); merchant names reject control characters; amounts bounded; page size bounded; request body size limited to 64 KB.
12. **DevOps services** (Jenkins, SonarQube, Artifactory, PostgreSQL) are never exposed publicly: Compose ports are bound to `127.0.0.1`.
13. **Dependencies:** no dependency with a known critical CVE when added; Sonar security rating A is required (§14). No `--no-verify`, no disabling TLS verification, no committed keystores.

---

## 9. Fraud detection, risk scoring, status and investigation rules

### 9.1 Detection and scoring
1. **DESIGN §6 is normative.** Implement the algorithms there exactly; do not reinterpret thresholds, inclusivity, baselines or counting.
2. **Packages:** `fraud` = SPI + five rules + engine + configuration; `risk` = scoring, classification, status mapping, explanation, assessment persistence. `fraud` does not import `transaction` (§3.2).
3. **Pure and deterministic:** rules read only `RuleContext` (candidate, customer snapshot, config snapshot, `TransactionHistoryPort`, `now`). No static state, no randomness, no clock reads, no I/O outside the port.
4. **The five rules** (codes fixed): `HIGH_VALUE, REPEATED_TXN, UNUSUAL_SPENDING, UNUSUAL_LOCATION, HIGH_FREQUENCY`. The engine evaluates **enabled** rules in that fixed order. A disabled rule is neither evaluated nor scored.
5. **Boundaries (all explicitly tested, §10.3):** amount comparisons are strict `>`; window membership is inclusive (`timestamp >= now − window`); repeated/frequency counts include the current transaction; baselines and known locations use **approved** transactions only, repeated/frequency use **all statuses** (D-08); text comparison after normalization (§4 rule 6); history excludes the candidate.
6. **Adding a rule** = one new `@Component` implementing `FraudRule` + one `RuleCode` + one seed row/validator entry. The engine and pipeline MUST NOT change (demonstrated by a test double in `T3-009`).
7. **Scoring:** `rawScore = Σ weight` of triggered enabled rules; `riskScore = min(100, rawScore)`; classification via thresholds (`< suspiciousMin` NORMAL, `< highRiskMin` SUSPICIOUS, else HIGH_RISK); status NORMAL→APPROVED, SUSPICIOUS→FLAGGED, HIGH_RISK→BLOCKED. Defaults and ranges: PRD Appendix A and DESIGN §6.8.
8. **Persisted per assessment (immutable):** `riskScore`, `rawScore`, classification, `triggeredRules` (code, name, weight, contribution, reason, customerSummary, evidence), `explanation`, `configSnapshot`.
9. **Explanation text** is exactly the template in DESIGN §6.7 including the fixed sentence "this score is a rule-based indicator, not a probability of fraud". Customer summaries and rule names are the constants in DESIGN §6.7/§10.2.
10. **Configuration changes** apply to the **next** transaction only and never alter stored assessments. Invalid configuration is rejected (400), never clamped or silently applied (`RuleConfigValidator`, DESIGN §6.8). Optimistic locking via `version` (409 `CONFIG_VERSION_CONFLICT`). Weight sums ≠ 100 are allowed with a `warnings` entry (D-17).
11. **Status and classification are separate fields**, stored separately, computed independently, and never derived from each other at read time.
12. Scoring unit tests use synthetic `RuleResult`s to verify weight arithmetic; the PRD §6 "worked examples" are weight arithmetic, not guaranteed end-to-end reachable amounts (e.g. HIGH_VALUE alone needs a high-spend history).

### 9.2 Transaction status and investigation
1. Alerts are created **inside the screening transaction** for SUSPICIOUS (`STANDARD`) and HIGH_RISK (`URGENT`); one per transaction; initial investigation status `UNDER_INVESTIGATION` (D-05) with the first history row `(NULL → UNDER_INVESTIGATION, changedBy NULL)`.
2. **State machine (DESIGN §8.2):** `UNDER_INVESTIGATION → CONFIRMED_FRAUD | FALSE_POSITIVE` (findings 10–2,000 chars) and `CONFIRMED_FRAUD | FALSE_POSITIVE → UNDER_INVESTIGATION` (reason 5–500 chars). Everything else → 409 `INVALID_STATUS_TRANSITION`.
3. `changeStatus` is one transaction: validate → update alert → insert history row → create/mirror `fraud_cases` → audit `ALERT_STATUS_CHANGED`.
4. **Invariants (tested):** investigation never modifies `risk_assessments`, `transactions.status`, `transactions.risk_*` or the alert's score/classification; `FALSE_POSITIVE` never unblocks a `BLOCKED` transaction (D-07, no release feature); notes and history rows are append-only and attributed (admin id, timestamp).
5. **Fraud cases (D-06):** created at the first final decision; later decisions update the same row (status, findings, decider, time); the history table keeps every decision.
6. **Notifications:** one per alert, templates in DESIGN §8.4, no rule thresholds. Customers see the alert's investigation status but **never** notes, findings, history, case records or configuration.

---

## 10. Testing standards

### 10.1 Layers and naming
| Layer | Tools | Naming / run by | Scope |
|---|---|---|---|
| Unit | JUnit 5, AssertJ, Mockito | `*Test` — Surefire (`./mvnw test`) | One class; no Spring context, no DB, no clock reads |
| Integration | `@SpringBootTest`, MockMvc, real PostgreSQL `frauddb_test` | `*IT` — Failsafe (`./mvnw verify`) | HTTP → DB paths, security, pipeline, concurrency |
| API (P1) | Postman | `tests/postman/` | Collection per module with assertions |
| Performance (P1) | JMeter | `tests/jmeter/` | 10/25/50 virtual users, concurrent same-/different-customer |
| Frontend (P2) | Vitest + RTL | `*.test.tsx` | Components, routing, forms |

### 10.2 Rules
1. Tests are deterministic: inject a controllable `Clock` (`MutableClock` test bean), seed `Random`, no `Thread.sleep` (use latches/awaiting), no dependence on test order or wall time.
2. Mock only **collaborators** (Mockito in service unit tests); never mock the class under test, entities or value objects. Use `@MockitoBean`/`@MockitoSpyBean` in Spring tests (`@MockBean` is removed in Boot 4).
3. **Integration tests use PostgreSQL**, never an in-memory DB (D-10). They run **single-threaded** (no parallel forks) because they share `frauddb_test`. A base class applies Flyway, truncates all application tables **except** the seeded configuration tables before each test, and restores rule configuration to PRD Appendix A defaults after any test that changed it. Tests commit real transactions (needed by concurrency tests), so they must not rely on rollback.
4. Each test asserts behaviour (a status, payload, row, audit entry) — no assertion-free tests; names state the behaviour (`rejectsAmountAboveLimit`). Arrange-Act-Assert.
5. Every new endpoint ships with: success case, validation failure, unauthenticated (401), wrong role (403), foreign resource (404 where applicable).
6. Bug fixes start with a failing test. Tests are never deleted or weakened to make a build pass (a changed expectation requires a logged reason).
7. Test data is synthetic. Test passwords/secrets are test-only constants and never match any real configuration.

### 10.3 Mandatory edge cases (P0; referenced by PRD §9)
* **Rules:** amount exactly equal to each limit (no trigger) and one cent above (trigger); history exactly `windowSeconds` old (counted) vs 1 ms older (not counted); `repeatCount`/`maxTransactions` exactly met and exceeded; tolerance 0 % vs > 0 %; merchant/location differing only by case, spaces or padding; insufficient history → fallback threshold, exactly `minHistoryCount` entries → median basis; even-count median rounding; blocked/flagged history excluded from baselines but included in repeat/frequency counts; registered location counts as known; disabled rule never scores; weights summing > 100 cap at 100; threshold values at exactly 29/30/59/60; classification and status mapping for every class.
* **Config:** every validator range (min, max, just outside), unknown keys rejected, stale `version` → 409, configuration change affects only the next transaction and the stored snapshot equals the configuration used.
* **Pipeline:** atomic rollback (no orphan assessment/alert/notification on failure); server timestamp cannot be supplied; client-supplied `customerId`/`status`/`role` ignored; deterministic counts under concurrent same-customer requests; lock timeout → 503.
* **Auth/RBAC:** role escalation attempt on register; expired/tampered/wrong-issuer token; disabled user's existing token; every endpoint × {anonymous, customer A, customer B, admin} (`T4-017`); customer B reads A's ids → 404.
* **Investigation:** all legal and illegal transitions; findings/reason required and length-checked; assessment, transaction status and score unchanged after every transition; false positive on a blocked transaction leaves it blocked; history attributed and ordered; case created once and mirrored.
* **Simulation:** bounds (count, interval, concurrency, per-customer cap 1,000), one run per customer, stop on disable/shutdown, each scenario's expected vs triggered rules.

### 10.4 Coverage expectations (enforced)
* JaCoCo line coverage **≥ 90 %** for packages `com.frauddetection.fraud..` and `com.frauddetection.risk..`; **≥ 70 %** overall bundle. Enforced by the JaCoCo `check` goal in `verify` — the build fails below target (DR-TST-01).
* Sonar Quality Gate also requires ≥ 80 % coverage on new code (§14).
* Excluded from coverage only: `*Application`, `@ConfigurationProperties` holders, plain DTO records, generated code. Exclusions are listed in `pom.xml` and justified; adding one needs a reason in the PR.
* Coverage is a floor, not a goal: boundary tests in §10.3 matter more than the percentage.

### 10.5 Postman and JMeter (P1)
Postman: one collection with an environment (`baseUrl`, tokens obtained by a login request script), folders per module, tests asserting status, schema fields and error codes; the run result export is stored under `docs/evidence/`. JMeter: plans in `tests/jmeter/`, parameterized by host/threads/ramp-up, results (summary, p95, throughput, error rate, machine specs) stored under `docs/evidence/`. A target is set **from measured results** (NFR-PERF-01); PRD §7's "p95 ≤ 500 ms at 25 users" stays a hypothesis until measured.

### 10.6 Evidence
Surefire/Failsafe XML, JaCoCo HTML/XML, Sonar dashboard screenshot, Jenkins stage view, Artifactory listing, Postman/JMeter results and UI screenshots are stored under `docs/evidence/` (no secrets visible).

---

## 11. Git and GitHub conventions

1. **One GitHub repository**; default branch `main` is always releasable (Jenkins green). Direct pushes to `main` are forbidden (branch protection where the plan allows; otherwise team rule recorded in the log).
2. **Branches** (short-lived, from `main`): `feature/<TASK-ID>-<slug>`, `fix/<TASK-ID>-<slug>`, `docs/<TASK-ID>-<slug>`, `chore/<TASK-ID>-<slug>`. **One task = one branch = one pull request** (gates excepted).
3. **Commits:** Conventional Commits — `<type>(<scope>): <imperative summary ≤ 72 chars> [<TASK-ID>]` with types `feat, fix, test, docs, refactor, chore, ci, build`, scope = module (`fraud`, `auth`, `ui`, `pipeline`…). Body explains *why* when not obvious. Commits are small, buildable and meaningful; no "wip", no mass formatting commits mixed with logic.
4. **Pull requests:** template with task ID, acceptance-criteria checklist, test evidence, risks. **Review by a supporting member listed in `todo.md`** (author ≠ reviewer). Merge only when: CI green, review approved, no unresolved comments, no secrets, docs updated. Squash-merge keeps `main` readable; the squash title follows the commit format.
5. **Never commit:** `.env`, credentials, keys, `target/`, `node_modules/`, IDE files, large binaries, database dumps containing credentials.
6. **Tags:** `v1.0.0` on the final verified `main` (T8-013).
7. Planning documents change only through a PR that also updates every affected document (PRD, DESIGN, TECH_RULES, todo, README).

---

## 12. Maven build and dependency management

1. **Layout:** `backend/pom.xml` (single module, packaging `jar`), parent `spring-boot-starter-parent`; Maven Wrapper (`mvnw`, `mvnw.cmd`, `.mvn/`) committed. All commands use `./mvnw -B -ntp` in CI.
2. **Coordinates:** `groupId com.frauddetection`, `artifactId fraud-detection-backend`, `version 1.0.0-SNAPSHOT` (D-13). Java via `<maven.compiler.release>21`.
3. **Dependencies:** versions come from the Boot BOM; add an explicit `<version>` only for something outside the BOM (JaCoCo, plugins) and pin it in `<properties>`. No `SNAPSHOT` third-party dependencies, no duplicate or unused dependencies, no `provided`/`system` scope tricks.
4. **Plugins (required):** `maven-compiler-plugin`; `maven-surefire-plugin` (`*Test`, configurable `skip` via `-DskipUnitTests`); `maven-failsafe-plugin` (`*IT`, `-DskipITs`, single fork); `jacoco-maven-plugin` (`prepare-agent`, `report`, `check` with the §10.4 rules; `append` on so unit + integration data merge in `target/jacoco.exec`); `spring-boot-maven-plugin` (`repackage` → executable JAR); `sonar-maven-plugin` (SonarScanner for Maven); `maven-enforcer-plugin` (Java ≥ 21, Maven ≥ 3.9); `maven-deploy-plugin` with `distributionManagement` pointing at Artifactory via properties.
5. **Resources:** `../database/migrations` → `db/migration` (D-11); `spring.flyway.locations=classpath:db/migration`.
6. **Lifecycle contract:** `test` = unit tests; `verify` = integration tests + JaCoCo report + coverage check; `package` = executable JAR; `deploy` = publish. The build MUST fail on compile errors, any test failure or coverage below target.
7. **Credentials** for deploy come only from `settings.xml` server `artifactory` resolved from environment variables/Jenkins Credentials — never from `pom.xml`.
8. **Reproducibility:** build a clean checkout on a second machine before each phase gate; the build must not depend on local state.

---

## 13. Docker and environment configuration

### 13.1 Compose services (local only; `infra/docker-compose.yml`, profiles for staged startup)
| Service | Profile | Image (pin at T0-003) | Host port (bound to `127.0.0.1`) | Persistent volume | Health check |
|---|---|---|---|---|---|
| `postgres` | `db` | `postgres:17.12` | 5432 | `pgdata` | `pg_isready` |
| `sonarqube` | `sonar` | `sonarqube:26.11.0.134175-community` | 9000 | `sonar_data`, `sonar_extensions`, `sonar_logs` | `/api/system/status` = UP |
| `artifactory` | `artifactory` | `releases-docker.jfrog.io/jfrog/artifactory-oss@sha256:37206853fd53d65afe3b1761ae1d1b23bb90e4ac93bd817d95f6b40eded3f173` (D-22) | 8082 (UI/router) | `artifactory_data` | router health endpoint |
| `jenkins` | `jenkins` | Custom image on `jenkins/jenkins:2.580.3-lts-jdk21` + pinned plugins (`infra/jenkins/`) | 8090 → container 8080 | `jenkins_home` | `/login` returns 200 |

Backend `8080` and Vite dev server `5173` run on the developer machine, not in Compose. All services share the Compose network `frauddetection-net`; Jenkins reaches PostgreSQL, SonarQube and Artifactory by service name. **The Docker socket is never mounted into any container.** Jenkins runs Maven inside its own container with JDK 21.

### 13.2 Rules
1. Every service has a health check, a named volume, `restart: unless-stopped`, and secrets from `.env` (git-ignored). `.env.example` (committed) lists **every** variable with a placeholder `CHANGE_ME`.
2. **Staged startup:** `docker compose --profile db up -d` first; add `sonar`, `artifactory`, `jenkins` as needed to save RAM. Measured footprint from `T0-010` (`docker stats --no-stream` on 8C/16T, 15.29 GiB host / 7.401 GiB WSL2 limit): PostgreSQL `122.2 MiB` (peak `123.5 MiB`), Jenkins `411.1 MiB` (peak `526.9 MiB`), SonarQube `1.536 GiB` (peak `2.04 GiB`), Artifactory OSS `4.163 GiB` (`~6.23 GiB` combined idle). Minimum host: 16 GB RAM, 4 cores, 20 GB disk (details in `docs/infra/INFRASTRUCTURE_FOOTPRINT.md`).
3. **WSL2:** SonarQube's Elasticsearch needs `vm.max_map_count ≥ 262144` (set via `.wslconfig`/kernel command line, documented in `T0-009`); cap WSL memory in `.wslconfig` so the host stays usable.
4. PostgreSQL init creates databases and **separate roles**: `frauddb`/`fraud_app`, `frauddb_test`/`fraud_test`, `sonarqube`/`sonar` (D-12). Artifactory OSS uses its default embedded database unless T0-003 decides otherwise.
5. Images are pinned to explicit tags — never `latest`.

### 13.3 Spring profiles and environment variables
Profiles: `dev` (default locally), `test` (integration tests, BCrypt strength 4), `prod` (public deployment only). Property names follow DESIGN §13.

| Variable | Used by | Rule |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | backend | `dev`/`test`/`prod` |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | backend, tests | `localhost` on the dev machine, `postgres` inside Jenkins; test runs point at `frauddb_test` |
| `APP_JWT_SECRET` | backend | ≥ 32 bytes, required, no default |
| `APP_JWT_EXPIRY_MINUTES` | backend | default 60 |
| `APP_SECURITY_BCRYPT_STRENGTH` | backend | 12 (4 only in `test`) |
| `APP_CORS_ALLOWED_ORIGINS` | backend | exact origins, comma-separated |
| `APP_BOOTSTRAP_ADMIN_EMAIL`, `APP_BOOTSTRAP_ADMIN_PASSWORD`, `APP_BOOTSTRAP_ADMIN_NAME` | backend | optional; used only when no admin exists |
| `APP_ANALYTICS_TIMEZONE` | backend | default `Asia/Kolkata` |
| `APP_LOCATIONS_ALLOWED` | backend | optional override of PRD Appendix B |
| `VITE_API_BASE_URL` | frontend | empty in dev (Vite proxy `/api` → `http://localhost:8080`) |
| `POSTGRES_PASSWORD`, `FRAUD_DB_PASSWORD`, `FRAUD_TEST_DB_PASSWORD`, `SONAR_DB_PASSWORD` | Compose | strong random values |
| `JENKINS_ADMIN_USER`, `JENKINS_ADMIN_PASSWORD` | Jenkins first run | not committed |
| `SONAR_TOKEN`, `ARTIFACTORY_USER`, `ARTIFACTORY_PASSWORD` | Jenkins only | stored as Jenkins Credentials (§15), never in `.env` committed files |

---

## 14. SonarQube analysis and Quality Gate

1. **Tooling:** SonarScanner for Maven (`./mvnw sonar:sonar`), project key `fraud-detection-system`, server `http://sonarqube:9000` in Jenkins / `http://localhost:9000` locally, token from `SONAR_TOKEN` (never in `pom.xml`).
2. **Analysis scope:** `backend/src/main/java`; tests are provided as test sources; coverage imported from `target/site/jacoco/jacoco.xml` (`sonar.coverage.jacoco.xmlReportPaths`); JUnit reports from Surefire/Failsafe. Frontend analysis is optional (P2).
3. **Quality Gate "Fraud Detection Gate"** (custom, assigned to the project; defined in `T6-005`):
   * New code: coverage **≥ 80 %**, duplicated lines **≤ 3 %**, reliability **A**, security **A**, maintainability **A**, security hotspots reviewed **100 %**.
   * Overall code: coverage **≥ 70 %**.
   * New-code period: *previous version* (everything is "new" on the first analysis).
4. **Enforcement:** the gate result is polled by Jenkins and a failing gate **aborts the pipeline before packaging/publishing** (§15). A red gate on `main` is a stop-the-line event.
5. **Never** lower a threshold, widen exclusions, mark a real issue "won't fix", or add `@SuppressWarnings`/`//NOSONAR` just to pass. Allowed: fix the code; or mark a *genuine* false positive with a written justification in Sonar and mention it in the PR. Threshold changes require a logged team decision.
6. **Community Build limitation (verify at T0-003):** if branch analysis is unavailable, Sonar analysis and the Quality Gate stages run for `main` only; feature branches still run build and tests. This does not weaken publishing, which happens only from `main`.
7. Sonar findings with severity Blocker/Critical must be fixed before a phase gate (`T6-006`).

---

## 15. Jenkins pipeline and Artifactory publishing

### 15.1 Pipeline rules
1. A single declarative **`Jenkinsfile` at the repository root**, multibranch or pipeline-from-SCM job, `agent any` (single Jenkins node).
2. `options`: `timestamps()`, `timeout(time: 45, unit: 'MINUTES')`, `disableConcurrentBuilds()`, `buildDiscarder(logRotator(numToKeepStr: '20'))`. Trigger: `pollSCM('H/5 * * * *')` (D-14; no webhook from the internet) or manual.
3. Tools come from the Jenkins image/Global Tool configuration (JDK 21, Maven Wrapper); no `sudo`, no Docker-in-Docker.
4. **Credentials only via Jenkins Credentials** with `withCredentials`/`withSonarQubeEnv`: IDs `sonar-token` (secret text), `artifactory-credentials` (username/password for a least-privilege *deployer* user), `fraud-test-db` (test database credentials). Secrets are never echoed, written to files in the workspace, or put in the `Jenkinsfile`.
5. Any non-zero exit fails the stage and the build. `post { always }` publishes JUnit and JaCoCo reports and archives artifacts; `post { failure }` records the failure.

### 15.2 Publishing rule (DR-JEN-02)
The JAR is published **only if** compile, unit tests, integration tests, coverage check, Sonar analysis **and** the Quality Gate all passed **and** the branch is `main`. A failing stage, test or gate MUST leave Artifactory unchanged. This is demonstrated, with evidence, in `T7-007` (failing test) and `T7-008` (failing gate).

### 15.3 The ten stages (in order)
| # | Stage | Action | Fails the build when |
|---|---|---|---|
| 1 | **Checkout** | SCM checkout | checkout fails |
| 2 | **Verify tooling** | `java -version`, `./mvnw -v`, PostgreSQL/Sonar/Artifactory reachable | a tool or service is missing |
| 3 | **Build** | `./mvnw -B -ntp clean compile` | compilation error |
| 4 | **Unit tests** | `./mvnw -B -ntp test` | any unit test fails |
| 5 | **Integration tests & coverage check** | `./mvnw -B -ntp verify -DskipUnitTests=true` (Failsafe + JaCoCo report + check; JaCoCo data merges with stage 4) | an IT fails or coverage < §10.4 |
| 6 | **Coverage & test reports** | publish JUnit + JaCoCo reports | report publishing fails |
| 7 | **SonarQube analysis** (`main`) | `./mvnw -B -ntp sonar:sonar` inside `withSonarQubeEnv` | analysis fails |
| 8 | **Quality Gate** (`main`) | `waitForQualityGate abortPipeline: true` (timeout 10 min) | gate not OK |
| 9 | **Package** | `./mvnw -B -ntp -DskipTests -DskipITs -DskipUnitTests=true -Djacoco.skip=true package`; archive JAR + SHA-256 | packaging fails |
| 10 | **Publish to Artifactory** (`main`, success only) | `./mvnw -B -ntp -DskipTests -DskipITs -DskipUnitTests=true -Djacoco.skip=true deploy` | upload fails |

Optional frontend stage (`npm ci`, `lint`, `build`, `test`) is **P2** (D-21) and never blocks stages 1–10.

### 15.4 Artifactory
* Repository **`fraud-detection-maven-local`** (Maven layout, D-13); artifact `com.frauddetection:fraud-detection-backend:1.0.0-SNAPSHOT`; one deployer user with deploy permission on this repo only; admin credentials never used by Jenkins.
* Verification: the published JAR is downloaded back with credentials, its SHA-256 equals the archived one, and `java -jar` starts with environment-supplied configuration and reports health `UP` (`T7-009`).
* Artifactory is reachable only on `127.0.0.1:8082`.

---

## 16. Logging, auditability, validation, exceptions, performance and concurrency

### 16.1 Logging
SLF4J only (`System.out`/`printStackTrace` forbidden). A request-id filter puts `requestId` in the MDC and every log line. Levels: `ERROR` unexpected failures (with stack trace, server-side only), `WARN` rejected/suspicious situations (bootstrap skipped, lock timeout), `INFO` startup and business milestones (alert created, run started/stopped), `DEBUG` off by default. Never log passwords, hashes, tokens, `Authorization` headers, JWT secrets or full request bodies; log ids rather than emails where possible. One log line per event; messages are plain text with `key=value` pairs.

### 16.2 Audit
Audit via `AuditService` only; actions exactly as DESIGN §9. Audit rows are written **in the same transaction** as the change they describe, except `LOGIN_FAILURE`, which uses `REQUIRES_NEW` so it survives a rollback. The table is append-only; `details` is sanitized (keys containing `password`, `hash`, `token`, `secret` are dropped). Audit completeness is verified by `T4-018`.

### 16.3 Validation (three layers)
(1) Jakarta Bean Validation on request records with the bounds in PRD §5 / DESIGN §10; (2) service-level invariants (state transitions, ownership, caps, cross-field rules); (3) database constraints (`CHECK`, `NOT NULL`, unique, FK). A violation of (3) that reaches the handler is a bug, never a user error message. Validation messages are plain, field-specific and never echo secrets.

### 16.4 Exception handling
`ApiException(ErrorCode)` → `GlobalExceptionHandler` maps to the status/code table in DESIGN §10.1. Also handled: bean-validation errors → 400 `VALIDATION_ERROR` with `errors[]`; unreadable body → 400 `MALFORMED_REQUEST`; missing/invalid token → 401 `UNAUTHENTICATED`; wrong role → 403 `FORBIDDEN`; optimistic-lock conflict → 409 `CONFIG_VERSION_CONFLICT`; lock timeout → 503 `PROCESSING_BUSY`; everything else → 500 `INTERNAL_ERROR` with a generic message. Business failures never use 500.

### 16.5 Performance and concurrency
1. **Latency budget:** screening is synchronous and runs inside one short transaction; nothing slow (network calls, `sleep`, large loops) may execute while the customer row lock is held.
2. **Query discipline:** history queries use the composite indexes in DESIGN §5.2, are windowed and limited, and are verified with `EXPLAIN` (`T6-014`); pagination is bounded (≤ 100); analytics aggregate in SQL, not in Java loops.
3. **Concurrency:** requests for the same customer are serialized by the row lock (D-09); different customers run in parallel. Deterministic counts are proven by `T3-021`.
4. **Pools:** Hikari pool sized explicitly (default 10) and ≥ the number of concurrently expected screening threads; the auto-simulation scheduler uses a bounded pool (`maxConcurrentRuns` = 20), daemon threads, `@PreDestroy` shutdown.
5. **Bounds everywhere:** run size, interval, concurrent runs, per-customer simulated cap (1,000), scenario size (12), request size, page size. No unbounded background task or table growth (NFR-REL-02).
6. **Measure before claiming:** JMeter results (10/25/50 users) are the only source for any throughput/latency statement (`T6-010`–`T6-013`).

---

## 17. Working protocol for Antigravity (and every contributor)

1. **Get work only from the utility.** From the repository root run `python docs/planning/next_task.py next --member <CODE>` (`YV`, `SK`, `YW`, `VK`). It returns exactly one eligible task: dependencies COMPLETED, owner AVAILABLE, highest priority. A result of `ACTION: RESUME` means finish the task already in progress.
2. **Start it:** `python docs/planning/next_task.py start <TASK-ID>`. Work on **only that task**; do not "while I'm here" extra features, files or refactors.
3. **Read before coding:** the task block, the PRD requirement IDs in its `requires` field, and the DESIGN/TECH_RULES sections it cites.
4. **Branch and commit** per §11. Write tests with the code (§10). Run `./mvnw -B -ntp clean verify` (backend) / `npm run lint && npm run build` (frontend) before opening the PR.
5. **Definition of done:** every acceptance criterion met and evidenced; build and tests green; no new Sonar Blocker/Critical; no secrets; docs updated where behaviour changed; supporting member reviewed.
6. **Complete it explicitly:** `python docs/planning/next_task.py done <TASK-ID> --evidence "<what was run/checked, with commit or report reference>" --confirm`. The tool never completes a task by itself and refuses without evidence and `--confirm`. Never edit a `status:` line in `todo.md` by hand.
7. **Blocked?** `block <TASK-ID> --reason "..."`, add a Change & Decision Log entry if a decision is needed, then run `next` again. **Member away?** `availability <CODE> UNAVAILABLE`; use `reassign` to let another member take over a task (the former owner becomes a supporter).
8. **Ambiguity or conflict** between documents → Change & Decision Log in `todo.md`, never a silent choice. A change to a decision requires updating every affected document in the same PR.
9. **Phase gates** (tasks named "Phase N gate") verify the whole phase: clean build, all tests, boundary review (§3.2), no leftover stubs, no secrets. A gate is completed only with real run evidence.
10. **Reporting:** state only what was actually done and verified. If something could not be run (e.g. a service was down), say so and leave the task IN_PROGRESS or BLOCKED.
11. **Validate the plan itself** whenever `todo.md` or `PRD.md` changes: `python docs/planning/next_task.py validate` MUST pass; `python docs/planning/next_task.py selftest` MUST pass when the utility changes.
