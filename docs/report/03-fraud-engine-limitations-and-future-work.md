# Chapter: Fraud Detection Engine, Limitations, and Future Work

## 1. Fraud Detection and Scoring Engine

The system evaluates every incoming transaction synchronously inside a PostgreSQL-backed per-customer advisory lock (`TransactionProcessingService`) using a deterministic, rule-based engine (`FraudRuleEngine` and `RiskScoringEngine`).

### 1.1 Detection Rules and Default Weights (`PRD Appendix A`)
| Evaluation Order | Rule Code | Default Weight | Trigger Condition |
|---:|---|---:|---|
| 1 | `HIGH_VALUE` | `30` | Amount strictly exceeds absolute limit (`50,000.00`) or `maxHistoryFactor` (`3.0x`) above customer approved maximum (after `minHistoryCount`) |
| 2 | `REPEATED_TXN` | `25` | Same normalized merchant and amount within `amountTolerancePct` (`0%`) occurs at least `repeatCount` (`2`) times in `windowSeconds` (`300s`), counting all statuses |
| 3 | `UNUSUAL_SPENDING` | `20` | Amount strictly exceeds `multiplier` (`3.0x`) of customer approved median (or `fallbackThreshold` `20,000.00` when approved count `< minHistoryCount` `5`) |
| 4 | `UNUSUAL_LOCATION` | `15` | Normalized location is absent from the customer's `registeredLocation` and approved locations within `lookbackDays` (`180`) |
| 5 | `HIGH_FREQUENCY` | `10` | Transaction count within `windowSeconds` (`60s`), including candidate and all statuses, strictly exceeds `maxTransactions` (`5`) |

### 1.2 Scoring, Classification, and Status Mapping
- **Score Calculation:** `rawScore` is the sum of weights of all **enabled** rules that triggered; `riskScore = min(100, rawScore)`. Disabled rules are skipped and never score.
- **Classification & Transaction Status:**
  - `riskScore < suspiciousMin` (`30`) → `NORMAL` → `APPROVED` (no alert created)
  - `suspiciousMin <= riskScore < highRiskMin` (`30–59`) → `SUSPICIOUS` → `FLAGGED` (`STANDARD` alert created)
  - `riskScore >= highRiskMin` (`>= 60`) → `HIGH_RISK` → `BLOCKED` (`URGENT` alert created)

### 1.3 Explainability and Immutability
- Each transaction persists an immutable `RiskAssessment` record containing `riskScore`, `rawScore`, `riskClassification`, `triggeredRules` (rule code, name, weight, contribution, internal reason, customer summary, and structured evidence), `explanation`, and `configSnapshot`.
- Every persisted `explanation` explicitly includes the fixed statement: *"this score is a rule-based indicator, not a probability of fraud."*
- Administrator rule/threshold updates apply only to subsequent transactions and never alter historical assessments. Customer-facing responses omit internal thresholds, raw evidence, investigation notes, and case records.

---

## 2. Limitations

1. **Rule-Based Indicator (Not a Probability):** The `riskScore` (`0–100`) is a deterministic sum of configured rule weights and **is not a statistical probability of fraud**.
2. **Uncalibrated Weights and Thresholds:** Default rule weights (`30, 25, 20, 15, 10`) and classification thresholds (`30`, `60`) are uncalibrated heuristic defaults chosen for demonstration rather than empirically calibrated against real fraud loss datasets.
3. **Synthetic Data Only:** All customer profiles, manual/auto-simulated transactions, and fraud scenarios use synthetic data; the system does not integrate with live card networks, payment gateways, or external identity bureaus.
4. **No Production Security / Compliance Claims:** While the application implements JWT Bearer authentication, BCrypt password hashing, RBAC, login throttling, RFC 7807 errors, and sanitized audit logging, it is an academic/demonstration system and makes **no PCI-DSS, SOC 2, or production compliance claims**.
5. **Single-Node In-Memory Auto-Simulation State:** Active auto-simulation schedules are tracked in-memory (`AutoSimulationService`) on a single backend instance.

---

## 3. Future Work

The following items are documented as future enhancements only and are **not implemented** in the current release:
1. **Email Notifications:** Alert notifications are currently delivered in-app only (`notifications` table and customer notification bell); outbound SMTP/email notifications remain a future enhancement.
2. **Empirical Weight Calibration:** Offline backtesting and sensitivity analysis to calibrate rule weights and thresholds against labeled datasets.
3. **Distributed Coordination:** Externalizing simulation state and rate-limiting locks (e.g. Redis) to support horizontal multi-instance backend scaling.
4. **Additional Signals & Case Exports:** Device-fingerprint history, velocity across merchant categories, and PDF/CSV case-dossier exports for investigators.
