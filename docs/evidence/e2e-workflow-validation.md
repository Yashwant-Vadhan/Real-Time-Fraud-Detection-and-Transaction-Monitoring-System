# End-to-End Workflow Validation Checklist (`T6-015`)

**Date:** 2026-12-04  
**Owner:** Vishal Khanna (`VK`)  
**Stack:** Vite dev server (`http://localhost:5173`) proxying `/api/v1` to Spring Boot (`http://localhost:8080`, `dev` profile) + PostgreSQL `frauddb`.  
*(Note: headless Chrome DevTools was unavailable on this host, so the full workflow was executed end-to-end through the Vite frontend origin `http://localhost:5173` and verified against `index.html` + all REST contracts.)*

## Checklist Results

| # | Workflow Step | Expected Outcome | Result | Observed Evidence |
|---|---|---|---|---|
| 1 | Frontend shell & locations | `GET /` serves React `#root`; `GET /api/v1/reference/locations` returns 16 locations | **PASS** | `FRONTEND_HTML_OK`, `count=16` |
| 2 | Customer registration & login | `POST /auth/register` (`201`) + `POST /auth/login` (`200`, `CUSTOMER` JWT) | **PASS** | `wf.1796402736@example.test` |
| 3 | Scenario 1: `HIGH_VALUE` | `expectedRulesTriggered=true`, 1 tx, notification generated | **PASS** | `txCount=1`, `notifs=1` |
| 4 | Scenario 2: `REPEATED` | `expectedRulesTriggered=true`, 3 tx | **PASS** | `txCount=3` |
| 5 | Scenario 3: `UNUSUAL_SPENDING` | `expectedRulesTriggered=true`, 6 tx, notification generated | **PASS** | `txCount=6`, `notifs=1` |
| 6 | Scenario 4: `UNUSUAL_LOCATION` | `expectedRulesTriggered=true`, 1 tx | **PASS** | `txCount=1` |
| 7 | Scenario 5: `HIGH_FREQUENCY` | `expectedRulesTriggered=true`, 6 tx | **PASS** | `txCount=6` |
| 8 | Scenario 6: `COMBO_VALUE_LOCATION` | `expectedRulesTriggered=true`, 1 tx, notification generated | **PASS** | `txCount=1`, `notifs=1` |
| 9 | Scenario 7: `COMBO_REPEAT_FREQUENCY` | `expectedRulesTriggered=true`, 6 tx, notification generated | **PASS** | `txCount=6`, `notifs=1` |
| 10 | Scenario 8: `COMBO_ALL` | `expectedRulesTriggered=true`, 6 tx, notifications generated | **PASS** | `txCount=6`, `notifs=6` |
| 11 | Admin note + `CONFIRMED_FRAUD` + Reopen | Note added, fraud case created, reopened to `UNDER_INVESTIGATION` | **PASS** | `caseId=832c54e2-...`, `reopenedStatus=UNDER_INVESTIGATION` |
| 12 | Admin note + `FALSE_POSITIVE` | Note added, alert & case mirrored to `FALSE_POSITIVE` | **PASS** | `caseId=857e9bf1-...`, `finalStatus=FALSE_POSITIVE` |
| 13 | Admin rule tuning & revert | `UNUSUAL_LOCATION` weight updated `15 -> 20` and reverted to `15` | **PASS** | `tunedWeight=20`, `revertedWeight=15` |
| 14 | Admin fraud cases & audit logs | Fraud cases & audit trail queryable with full entries | **PASS** | `casesTotal=7`, `auditsTotal=528` |
