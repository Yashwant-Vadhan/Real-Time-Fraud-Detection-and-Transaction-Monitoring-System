# Frontend-Backend Integration Pass (`T5-026`)

**Date:** 2026-12-04  
**Owner:** Vishal Khanna (`VK`)  
**Environment:**
- Backend: Spring Boot (`dev` profile) on `http://localhost:8080` connected to PostgreSQL `frauddb`
- Frontend: Vite dev server on `http://localhost:5173` proxying `/api` -> `http://localhost:8080`

## Verified End-to-End Flows (via `http://localhost:5173/api/v1`)

1. **Public & Auth Flow**
   - `GET /reference/locations` -> `200 OK`
   - `POST /auth/register` -> `201 Created` (`CUSTOMER` role)
   - `POST /auth/login` -> `200 OK` (JWT `Bearer` token issued)
   - `GET /auth/me` -> `200 OK` (returns `id`, `name`, `email`, `role`, `customerId`)
2. **Customer Flow**
   - `GET /customer/overview` -> `200 OK` (`totals`, `riskDistribution`, `totalApprovedAmount`, `trend`, `recentTransactions`, `unreadNotifications`, `openAlerts`)
   - `POST /customer/transactions` -> `201 Created` (`status=FLAGGED`, `riskScore=50`, `alertId` populated)
   - `GET /customer/simulator/limits`, `GET /customer/simulator/auto/status`, `GET /customer/simulator/scenarios` -> `200 OK`
   - `POST /customer/simulator/scenarios/HIGH_VALUE/run` -> `200 OK` (`transactions`, `expectedRules`, `triggeredRules`)
   - `GET /customer/transactions`, `GET /customer/alerts`, `GET /customer/alerts/{id}` -> `200 OK`
   - `GET /customer/notifications`, `POST /customer/notifications/{id}/read` -> `200 OK` / `204 No Content`
   - `GET /customer/profile` -> `200 OK`
3. **Admin Flow**
   - `POST /auth/login` (`admin@fraud.local`) -> `200 OK` (`ADMIN` role)
   - `GET /admin/analytics/summary`, `GET /admin/analytics/risk-distribution`, `GET /admin/analytics/trend?days=7` -> `200 OK`
   - `GET /admin/transactions`, `GET /admin/alerts`, `GET /admin/alerts/{id}` -> `200 OK`
   - `POST /admin/alerts/{id}/notes` -> `201 Created`
   - `POST /admin/alerts/{id}/status` (`CONFIRMED_FRAUD` with `findings`) -> `200 OK` (fraud case created)
   - `GET /admin/fraud-cases`, `GET /admin/fraud-cases/{id}` -> `200 OK`
   - `GET /admin/customers`, `GET /admin/customers/{id}` -> `200 OK`
   - `GET /admin/rules` -> `200 OK` (5 rules)
   - `GET /admin/audit-logs` -> `200 OK`

## Notes
- No frontend-backend contract mismatches were found; every DTO shape aligns with `frontend/src/types/*.ts`.
- Note for local `.env` setup: `APP_LOCATIONS_ALLOWED` should be a comma-separated list of allowed city/location names (or left unset to use `application-dev.yml` defaults).
