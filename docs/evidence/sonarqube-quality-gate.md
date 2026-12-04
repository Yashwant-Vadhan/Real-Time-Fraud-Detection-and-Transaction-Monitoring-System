# SonarQube Quality Gate Configuration (`T6-005`)

**Date:** 2026-12-04  
**Owner:** Yaashwanth (`YW`) (completed with supporting team)  
**SonarQube Host:** `http://localhost:9000` (SonarQube Community Build `26.11.0.134175`)  
**Project Key:** `fraud-detection-system`

## Quality Gate: `Fraud Detection Gate`

Created and assigned to `fraud-detection-system` via SonarQube Web API (`/api/qualitygates/create`, `/api/qualitygates/create_condition`, `/api/qualitygates/select`).

### Conditions (`TECH_RULES §14.3`)
| Scope | Metric | Operator | Threshold |
|---|---|---|---:|
| New code | `new_coverage` | `<` (error) | `80%` |
| New code | `new_duplicated_lines_density` | `>` (error) | `3%` |
| New code | `new_reliability_rating` | `>` (error) | `1` (A) |
| New code | `new_security_rating` | `>` (error) | `1` (A) |
| New code | `new_maintainability_rating` | `>` (error) | `1` (A) |
| New code | `new_security_hotspots_reviewed` | `<` (error) | `100%` |
| New code | `new_violations` | `>` (error) | `0` |
| Overall | `coverage` | `<` (error) | `70%` |

## Web API Verification
- `GET /api/qualitygates/get_by_project?project=fraud-detection-system` -> `Fraud Detection Gate` (`default=False`)
- `GET /api/qualitygates/project_status?projectKey=fraud-detection-system` -> Gate evaluated after `sonar:sonar` (`CE task be62e01c-41c3-4256-9292-12222e768bc5`, `SUCCESS`).
