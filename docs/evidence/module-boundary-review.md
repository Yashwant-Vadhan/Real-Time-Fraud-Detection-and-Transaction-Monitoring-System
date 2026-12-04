# Module Boundary Review (`T6-016`)

Reviewed all Java source imports under `backend/src/main/java/com/frauddetection` against `TECH_RULES.md §3.2` and `DESIGN.md §2.4`.

## Findings & Fixes Applied

1. **Cross-module entity & repository imports eliminated:**
   - `TransactionProcessingService` (`transaction`) previously imported `alert.domain.FraudAlert`. Added `AlertService.createAlertSummaryFor(...)` returning `AlertSummaryView` and switched `TransactionProcessingService` to consume the DTO.
   - `AdminAlertQueryService` and `InvestigationService` (`investigation`) previously imported `FraudAlert`, `InvestigationStatusHistory`, `FraudAlertRepository`, `FraudAlertSpecifications`, and `InvestigationStatusHistoryRepository` from `alert`. Added `AlertQueryService.findAlerts(...)`, `AlertQueryService.findStatusHistoryViews(...)` (`AlertStatusHistoryView`), and `AlertService.transitionInvestigationStatus(...)` inside `alert`, and switched `investigation` to call `AlertQueryService` and `AlertService` exclusively.

2. **Module dependency cycles eliminated (strict DAG achieved):**
   - `auth <-> customer`: Declared `CustomerDirectoryPort` in `auth.service` and implemented `CustomerDirectoryAdapter` in `customer.service`; updated `LoginService` and `RegistrationService`.
   - `alert <-> transaction`: Declared `CustomerAlertTransactionPort` in `alert.service` and implemented `JpaCustomerAlertTransactionAdapter` in `transaction.service`; updated `CustomerAlertQueryService`.
   - `customer <-> transaction` & `customer <-> alert`: Declared `CustomerTransactionStatsPort` and `CustomerAlertCountPort` in `customer.service`, implemented by `JpaCustomerTransactionStatsAdapter` (`transaction.service`) and `JpaCustomerAlertCountAdapter` (`alert.service`); updated `AdminCustomerQueryService` and `AdminCustomerController`.

## Verification Results

- Cross-module `repository` or `@Entity` imports: **0**
- Controllers importing repositories or containing business logic: **0**
- `common` imports of business modules: **0**
- `fraud` imports of `transaction`: **0** (`TransactionHistoryPort` / `JpaTransactionHistoryAdapter`)
- Module dependency graph cycles (DFS over all 12 modules): **0**
- Full `./mvnw -B -ntp verify` suite: **PASS** (140 unit tests + 141 integration tests)
