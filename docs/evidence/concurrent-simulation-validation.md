# Concurrent Simulation Validation (`T6-012`)

Validated concurrent automatic simulations, concurrent fraud scenarios, resource bounds, and clean shutdown via [ConcurrentSimulationValidationIT.java](file:///d:/Real-Time-Fraud-Detection-and-Transaction-Monitoring-System/backend/src/test/java/com/frauddetection/simulation/ConcurrentSimulationValidationIT.java) against `frauddb_test`.

## Scenarios & Assertions Verified

1. **20-run concurrency bound & 21st rejection:**
   - Started 20 concurrent `AutoSimulationService` runs (`count=2`, `intervalSeconds=2`) for 20 distinct customers; all 20 entered `RUNNING` and completed deterministically (`generated=2`, `lastError=null`).
   - Attempted a 21st concurrent run while the 20 runs were active; rejected with `409 SIMULATION_CAPACITY_REACHED`.
2. **Parallel fraud scenario execution:**
   - Executed 6 deterministic scenarios (`HIGH_VALUE`, `REPEATED`, `UNUSUAL_LOCATION`, `HIGH_FREQUENCY`, `COMBO_VALUE_LOCATION`, `COMBO_ALL`) concurrently across 6 distinct customers via a 6-thread pool.
   - All 6 completed cleanly with `expectedRulesTriggered=true`.
3. **Bounded thread pool & clean shutdown:**
   - Verified active `auto-sim-*` threads stayed `<= 20` during execution.
   - Invoked `AutoSimulationService.shutdown()` (`@PreDestroy`) and verified `0` live `auto-sim-*` threads and `0` active or waiting HikariCP database connections.
