# SonarQube Findings Resolution (`T6-006`)

**Date:** 2026-12-04  
**Owner:** Yashwant Vadhan (`YV`) (with supporting team)  
**SonarQube Project:** `fraud-detection-system` (`CE task f162af12-f81a-4b45-b124-fbd03999df63`)

## Final Quality Gate & Metrics
- **Quality Gate (`Fraud Detection Gate`):** **`OK` (PASSED)**
- **Open Issues:** `0` (`0` Blocker, `0` Critical, `0` Major)
- **Bugs:** `0` | **Vulnerabilities:** `0` | **Code Smells:** `0` | **Security Hotspots:** `0`
- **Coverage:** `89.4%` overall (`>= 70%` gate) | **Duplication:** `0.8%` (`0.0%` on new code, `<= 3%` gate) | **Tests:** `282`

## Code Fixes Applied
1. **`AutoSimulationService.java` (`java:S2445`):** Added a dedicated `final Object lock = new Object()` monitor on `RunState` instead of synchronizing on method/lambda parameter `run`.
2. **`AdminBootstrapService.java` (`java:S8786` / `java:S5998`):** Replaced the regex `BASIC_EMAIL` check with linear character/index validation in `isValidEmail(String)` (eliminating backtracking and regex stack depth).
3. **`AutoSimulationControllerIT.java`:** Added `@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)` so `@AfterEach autoSimulationService.shutdown()` does not leave a closed `ThreadPoolTaskScheduler` for subsequent integration test classes.

## Genuine False Positives Marked in SonarQube (with Written Justification)
1. **`SecurityConfig.java:59` (`java:S4502`, Critical):** Stateless REST API authenticating via `Authorization: Bearer <JWT>` (`SessionCreationPolicy.STATELESS`) with no cookie-based session auth; CSRF protection is intentionally disabled.
2. **`AnalyticsQueryRepository.java:67,89,102` (`java:S2077`, Major):** `buildTimeWhere(...)` only interpolates hardcoded column-name literals and `?` JDBC bind placeholders; zero user-supplied strings are concatenated.
