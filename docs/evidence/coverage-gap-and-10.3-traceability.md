# Coverage Gap Analysis & TECH_RULES §10.3 Traceability (`T6-002`)

**Date:** 2026-12-04  
**Owner:** Vishal Khanna (`VK`)  
**Verification Run:** `./mvnw.cmd -B -ntp clean verify` (`140` unit + `141` integration = `281` tests, `0` failures, JaCoCo `check` goals passed)

## 1. JaCoCo Class-by-Class Review

- **Overall line coverage:** `94.26%` (threshold: `>= 70%`) — **PASS**
- **`com.frauddetection.fraud..` line coverage:** `92.90%` (threshold: `>= 90%`) — **PASS**
- **`com.frauddetection.risk..` line coverage:** `96.50%` (threshold: `>= 90%`) — **PASS**

Out of `214` classes in `backend/target/site/jacoco/jacoco.csv`, `22` individual classes sit below their package/overall floor (`<90%` in `fraud`/`risk` or `<70%` elsewhere). None represent untested business logic:
- **JPA entity boilerplate / unused accessors:** `CustomerProfile` (`56.5%`), `FraudRuleConfiguration` (`51.7%`), `RiskClassificationConfig` (`63.2%`), `RiskAssessment` (`75.0%`), `User` (`72.7%`), `AuditLog` (`77.8%`), `Transaction` (`80.0%`), `InvestigationNote` (`87.5%`)
- **Configuration properties / startup entry point:** `FraudDetectionApplication` (`25.0%`), `SimulationProperties` (`81.4%`), `AnalyticsProperties` (`83.3%`), `JwtProperties` (`85.0%`), `SecurityProperties` (`85.7%`)
- **Defensive exception / fallback branches:** `ApiException` (`66.7%`), `GlobalExceptionHandler` (`77.6%`), `RuleConfigValidator` (`83.9%` — rare null/malformed type fallbacks), `AllowedLocationValidator` (`83.3%`), `CurrentCustomerProvider` (`84.6%`), `AdminCustomerQueryService` (`84.8%`), `SyntheticTransactionGenerator` (`85.7%`), `FraudScenarioCode` (`87.5%`), `AlertQueryService` (`89.5%`)

Because every mandatory `TECH_RULES §10.3` edge case is already covered by named behavioural tests and all JaCoCo gates pass with wide margin (`+24.26%` overall, `+2.90%` `fraud`, `+6.50%` `risk`), no artificial line-chasing tests were added.

---

## 2. TECH_RULES §10.3 Mandatory Edge-Case Traceability Matrix

### 2.1 Rules
| §10.3 Edge Case | Test Class | Test Method(s) |
|---|---|---|
| Amount strictly `>` limit (equal = no trigger, +0.01 = trigger) | `HighValueRuleTest`, `RuleBoundaryScoringAndConfigTest` | `doesNotTriggerAtExactAbsoluteLimitAndTriggersOneCentAbove`, `highValueStrictComparisonAtAbsoluteLimitAndCustomerHistoryMaxFactor` |
| History window inclusive (`now - windowSeconds`) vs 1 ms older excluded | `RepeatedTxnRuleTest`, `RuleBoundaryScoringAndConfigTest`, `RuleBoundaryPostgresIT`, `JpaTransactionHistoryAdapterIT` | `respectsInclusiveWindowBoundaryAndZeroTolerance`, `repeatedTxnWindowExactMillisecondToleranceZeroVsNonZeroAndCountBoundary`, `windowBoundariesAreInclusiveAtExactWindowSecondsAndExcludeOneMillisecondOlder`, `allSixPortMethodsRespectInclusiveWindowBoundaryStatusFiltersLimitsAndCustomerIsolation` |
| `repeatCount` / `maxTransactions` exactly met and exceeded | `HighFrequencyRuleTest`, `RuleBoundaryScoringAndConfigTest` | `countsAllStatusesWithinInclusiveWindowAndTriggersStrictlyAboveMax`, `unusualLocationAndHighFrequencyBoundaries` |
| Tolerance `0%` vs `> 0%` | `RepeatedTxnRuleTest`, `RuleBoundaryScoringAndConfigTest` | `respectsInclusiveWindowBoundaryAndZeroTolerance`, `appliesPositiveAmountTolerance`, `repeatedTxnWindowExactMillisecondToleranceZeroVsNonZeroAndCountBoundary` |
| Merchant / location differing only by case, spaces, or padding | `RuleBoundaryPostgresIT`, `TestDataBuildersTest` | `normalizationMatchesMerchantAndLocationAcrossCaseAndExtraWhitespaceInPostgres` |
| Insufficient history -> fallback threshold; exact `minHistoryCount` -> median; even-count median rounding | `UnusualSpendingRuleTest`, `RuleBoundaryScoringAndConfigTest` | `usesFallbackThresholdWhenHistoryBelowMinHistoryCount`, `usesMedianWithEvenRoundingAndOddMiddleWhenSufficientHistory`, `unusualSpendingInsufficientHistoryFallbackExactMinHistoryAndEvenMedianHalfUpRounding` |
| Blocked/flagged history excluded from baselines, included in repeat/frequency | `RuleBoundaryPostgresIT`, `UnusualLocationRuleTest` | `baselinesExcludeBlockedAndFlaggedWhileRepeatedAndFrequencyCountAllStatuses`, `treatsRegisteredAndApprovedLookbackLocationsAsKnownAndExcludesFlaggedOrExpired` |
| Registered location counts as known | `UnusualLocationRuleTest`, `RuleBoundaryScoringAndConfigTest` | `treatsRegisteredAndApprovedLookbackLocationsAsKnownAndExcludesFlaggedOrExpired`, `unusualLocationAndHighFrequencyBoundaries` |
| Disabled rule never scores; weights > 100 cap at 100 | `FraudRuleEngineTest`, `RiskScoringEngineTest`, `RuleBoundaryScoringAndConfigTest`, `RuleBoundaryPostgresIT`, `PipelineIT` | `evaluatesEnabledRulesInFixedOrderAndSkipsDisabledRules`, `sumsEnabledTriggeredWeightsCapsAt100AndIgnoresDisabledRules`, `disabledRuleNeverScoresWeightsCapAt100AndThresholdBoundariesMapCorrectly`, `disabledRuleInDatabaseConfigIsNotEvaluatedOrScored`, `highRiskMultiRuleOverflowCapsScoreAt100AndPersistsBlockedStatus` |
| Threshold boundaries `29/30/59/60` and class/status mapping | `RiskClassifierAndStatusMapperTest`, `RuleBoundaryScoringAndConfigTest`, `ScoringValidationTest` | `classifiesDefaultBoundaryScoresAndCustomThresholds`, `mapsEveryRiskClassificationToTransactionStatus`, `disabledRuleNeverScoresWeightsCapAt100AndThresholdBoundariesMapCorrectly` |

### 2.2 Config
| §10.3 Edge Case | Test Class | Test Method(s) |
|---|---|---|
| Every validator range (min, max, just outside) & unknown keys rejected | `RuleConfigValidatorTest`, `RuleBoundaryScoringAndConfigTest` | `acceptsValidBoundaryParametersForAllFiveRulesAndThresholds`, `rejectsUnknownKeysOutOfRangeAndCrossFieldViolations`, `configValidatorChecksEveryMinMaxJustOutsideAndUnknownKey` |
| Stale `version` -> `409` | `RuleBoundaryPostgresIT`, `AdminRuleControllerIT` | `staleVersionUpdateFailsWithOptimisticLockConflict`, `returnsRulesUpdatesWithOptimisticLockingWarningsAndAudits` |
| Config change affects next transaction only; stored snapshot equals config used | `ConfigChangeIT`, `RuleBoundaryPostgresIT`, `PipelineIT` | `configChangesApplyToNextTransactionOnlyAndLeaveEarlierAssessmentsByteIdentical`, `configChangeAffectsOnlyNextEvaluationAndCapturedSnapshotPreservesPriorConfig`, `persistedAssessmentIsImmutableAcrossSubsequentRuleConfigurationChanges` |

### 2.3 Pipeline
| §10.3 Edge Case | Test Class | Test Method(s) |
|---|---|---|
| Atomic rollback (no orphan assessment/alert/notification) | `PipelineIT`, `PipelineAlertIntegrationIT`, `TransactionProcessingIT` | `injectedFailureDuringAssessmentSaveRollsBackTransactionAndLeavesNoOrphanRows`, `failureAfterAlertCreationRollsBackTransactionAssessmentAlertNotificationAndAudit`, `rollsBackTransactionWhenFailureOccursAfterPersistence` |
| Server timestamp cannot be supplied; client `customerId`/`status`/`role` ignored | `CustomerTransactionControllerIT`, `TransactionApiIT`, `RegistrationAndLocationsIT` | `createsManualTransactionAndIgnoresClientSuppliedServerFields`, `manualCreateAssignsServerTimestampIgnoresSpoofedFieldsAndAppearsInCustomerAndAdminViews`, `registersCustomerIgnoresClientRoleCreatesProfileAndAudits` |
| Deterministic counts under concurrent same-customer requests; lock timeout -> `503` | `ConcurrencyIT`, `TransactionProcessingIT` | `parallelSameCustomerRequestsProduceIdenticalDeterministicOutcomesAcross20Runs`, `heldLockTimeoutReturnsHttp503ProcessingBusyWithNoPartialPersistence`, `heldLockPast10SecondsFailsAndMapsTo503ProcessingBusy` |

### 2.4 Auth / RBAC
| §10.3 Edge Case | Test Class | Test Method(s) |
|---|---|---|
| Role escalation attempt on register | `AuthIT`, `RegistrationAndLocationsIT` | `roleInjectionOnRegisterIsIgnoredAndNeverGrantsAdminAccess`, `registersCustomerIgnoresClientRoleCreatesProfileAndAudits` |
| Expired / tampered / wrong-issuer token | `RbacIT`, `TestJwtHelperTest` | `expiredTokensReturn401`, `tamperedWrongSecretAndMalformedTokensReturn401`, `wrongIssuerTokenReturns401` |
| Disabled user's existing token / disabled login | `AuthIT`, `LoginServiceTest` | `loginRejectsUnknownWrongPasswordAndDisabledAccountsWithIdentical401`, `unknownEmailWrongPasswordAndDisabledUserProduceIdenticalErrorAndAuditFailure` |
| Every endpoint x {anonymous, customer A, customer B, admin} | `AuthorizationMatrixIT`, `RbacIT` | `everyEndpointInDesignSection10IsCoveredAndEnforcesAuthorizationMatrix`, `customerTokenOnAdminRoutesReturns403AndAdminTokenOnCustomerRoutesReturns403` |
| Customer B reads A's IDs -> `404` | `CustomerTransactionQueryIT`, `CustomerAlertControllerIT`, `NotificationServiceTest` | `returnsCustomerSafeDetailForOwnTransactionAnd404ForForeignTransaction`, `listsFiltersPaginatesEnforcesOwnershipAndStripsInternalInvestigationData`, `markAsReadSetsReadStateAndRejectsForeignNotification` |

### 2.5 Investigation
| §10.3 Edge Case | Test Class | Test Method(s) |
|---|---|---|
| All legal & illegal transitions; findings/reason length-checked | `InvestigationIT`, `InvestigationServiceTest`, `InvestigationStatusIT` | `everyLegalAndIllegalTransitionValidationHistoryAttributionAndInvariantsHold`, `illegalAndNoOpTransitionsThrowConflict`, `invalidFindingsOrReasonLengthThrowsValidationError` |
| Assessment, transaction status & score unchanged; `FALSE_POSITIVE` leaves `BLOCKED` blocked | `InvestigationIT`, `InvestigationStatusIT`, `AlertServiceTest` | `everyLegalAndIllegalTransitionValidationHistoryAttributionAndInvariantsHold`, `transitionsWorkEnforceConflictsAndLeaveAssessmentTransactionAndAlertScoreUnchanged`, `fraudAlertExposesNoScoreOrClassificationMutators` |
| History attributed & ordered; case created once & mirrored | `InvestigationIT`, `FraudCaseIT`, `FraudCasesIT` | `everyLegalAndIllegalTransitionValidationHistoryAttributionAndInvariantsHold`, `caseIsCreatedOnceMirroredOnReDecisionsAndQueryableViaD10AndD11`, `caseLifecycleListFiltersAndDetailWorkEndToEnd` |

### 2.6 Simulation
| §10.3 Edge Case | Test Class | Test Method(s) |
|---|---|---|
| Bounds (count, interval, concurrency, per-customer cap 1,000) | `SimulatorApiIT`, `AutoSimulationServiceTest`, `SimulationCapServiceTest`, `SimulationPropertiesTest` | `returnsConfiguredLimitsAndCountsOnlyNonManualTransactionsTowardCap`, `enforcesBoundsAndThree409ConflictCodes`, `enforcesPerCustomerCapAtBoundary`, `rejectsOutOfRangeAutoSimulationBoundsAndEnforces401And403` |
| One run per customer; stop on disable/shutdown | `AutoSimulationServiceTest`, `SimulatorApiIT` | `enforcesBoundsAndThree409ConflictCodes`, `stopsWhenAccountDisabledOrCapReachedMidRunOrOnShutdown`, `startsAutoRunObservesGeneratedProgressViaStatusAndStopsCleanly` |
| Each scenario's expected vs triggered rules | `ScenarioIT`, `FraudScenarioControllerIT`, `FraudScenarioServiceTest` | `eightScenariosMatchDesign75TableAndPersistAlertsReadyAssessments`, `allEightScenariosProduceDesignOutcomesOnFreshCustomersAndRecordAuditLogs`, `disablingRuleViaAdminApiSetsExpectedRulesTriggeredFalseWithoutErrorAndReactsToConfigChanges` |
