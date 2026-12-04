# Risk Wording, Accessibility, and Responsive Checklist (`T5-025`)

**Scope:** Every route in `DESIGN.md §11.2` and shared UI components in `frontend/src/`.  
**Verification Date:** 2026-12-04  
**Static Checks:**
- Banned-word scan (`probability|likelihood|chance of fraud` across `frontend/src/**/*.{ts,tsx}`): **PASS** — only occurs in the required disclaimer `"Not a probability of fraud"` (`RiskScoreLabel.tsx`) and `"not a probability of fraud"` (`AuthLayout.tsx`).
- `npm run format:check`, `npm run lint`, `npm run build` (`tsc -b && vite build`): **PASS** (0 errors, 0 warnings).

---

## 1. Cross-Cutting Controls & Component Guarantees

| Criterion | Implementation Evidence | Status |
|---|---|---|
| Risk score wording & tooltip (`FR-RSK-05`) | `RiskScoreLabel.tsx` renders `"{score}/100"`, caption `"Risk score (rule-based indicator)"`, `title="Not a probability of fraud"`, `tabIndex={0}`, `aria-label="Risk score (rule-based indicator). Not a probability of fraud."` | PASS |
| No banned fraud-probability claims | `Select-String` across `frontend/src` confirms zero claims that score is a probability/likelihood/chance of fraud | PASS |
| Non-color status indicators | `Badge.tsx`, `RiskBadge.tsx`, `StatusBadge.tsx`, `SeverityBadge.tsx`, `InvestigationStatusBadge.tsx` always render icon + visible text label | PASS |
| Form labels & validation `aria` | `Input.tsx` and `Select.tsx` bind `<label htmlFor>` via `useId()`, `aria-invalid`, `aria-describedby`, and `role="alert"` on errors | PASS |
| Dialog focus management | `Modal.tsx` and `Drawer.tsx` set `role="dialog"`, `aria-modal="true"`, `aria-labelledby`, and `useFocusTrap` (Tab cycle + Escape + focus return) | PASS |
| Chart accessibility | `ChartFrame.tsx` provides summary text and accessible data-table fallback toggle; `chartFormat.ts` respects `prefers-reduced-motion` | PASS |
| Contrast (`>= 4.5:1`) | Semantic palette in `styles/tokens.css` matches `DESIGN.md §11.1` (`#0F172A` on `#FFFFFF`/`#F8FAFC`, `#15803D` on `#DCFCE7`, `#B45309` on `#FEF3C7`, `#B91C1C` on `#FEE2E2`, `#0369A1` on `#E0F2FE`) | PASS |
| Responsive breakpoints (`360 / 768 / 1024 / 1280`) | `SidebarShell.tsx` collapses sidebar into mobile drawer below `lg` (`1024px`); `Table.tsx` wraps tables in `overflow-x-auto`; page grids use `sm:` / `md:` / `lg:` breakpoints | PASS |
| Loading / Empty / Error states | Every data page renders `Skeleton` loading, `EmptyState` with hint, and `ErrorState` with Retry | PASS |

---

## 2. Route-by-Route Audit (`DESIGN.md §11.2`)

| Route | Screen | States (Load/Empty/Error) | Keyboard & Labels | Responsive (`360–1280`) | Status |
|---|---|---|---|---|---|
| `/login` | `LoginPage.tsx` | Form submit loading + inline server error | `<Input>` labels, Tab/Enter submit | Centered `max-w-md` card in `AuthLayout` | PASS |
| `/register` | `RegisterPage.tsx` | Location load + inline server/field errors | `<Input>` & `<Select>` labels, password hint | Centered `max-w-md` card in `AuthLayout` | PASS |
| `/customer` | `OverviewPage.tsx` | `Skeleton`, `EmptyState` CTA, `ErrorState` Retry | `RiskBadge`, `StatusBadge`, keyboard-navigable links | `sm:grid-cols-2 lg:grid-cols-4`, `lg:grid-cols-2` | PASS |
| `/customer/transactions` | `TransactionsPage.tsx` | `Skeleton`, `EmptyState`, `ErrorState` Retry | Filter labels, `Table` Enter/Space row open, `Drawer` focus trap | Responsive filter grid + `overflow-x-auto` table | PASS |
| `/customer/alerts` | `AlertsPage.tsx` | `Skeleton`, `EmptyState`, `ErrorState` Retry | `<Select>` label, `<button>` alert cards, `Drawer` focus trap, `RiskScoreLabel` | `md:grid-cols-2` card grid | PASS |
| `/customer/simulator` | `SimulatorPage.tsx` | Manual/Auto/Scenario loading, error, cooldown states | Form labels, tab/button controls, "Simulated transactions only." banner | Responsive 3-panel layout | PASS |
| `/customer/profile` | `ProfilePage.tsx` | `Skeleton`, `ErrorState` Retry | Read-only semantic `<dl>` fields | Single-column responsive card | PASS |
| `/admin` | `AdminOverviewPage` | `Skeleton`, chart empty states, `ErrorState` Retry | Days selector, `StatCard`, `ChartFrame` table toggle | `sm:grid-cols-2 lg:grid-cols-3`, `lg:grid-cols-2` | PASS |
| `/admin/transactions` | `AdminTransactionsPage` | `Skeleton`, `EmptyState`, `ErrorState` Retry | Search/filter labels, `Table` keyboard row open, `Drawer` | Responsive filter grid + `overflow-x-auto` | PASS |
| `/admin/alerts` | `AdminAlertsPage` | `Skeleton`, `EmptyState`, `ErrorState` Retry | Filter labels, `SeverityBadge`, `RiskBadge`, `InvestigationStatusBadge` | Responsive filters + `overflow-x-auto` | PASS |
| `/admin/alerts/:alertId` | `AlertDetailPage.tsx` | `Skeleton`, `EmptyState`, `ErrorState` Retry | Note `<textarea>` label, Status `<Select>`, Findings/Reason `<textarea>`, confirm `Modal` focus trap | `lg:grid-cols-3` stacked on mobile | PASS |
| `/admin/customers` | `CustomersPage.tsx` | `Skeleton`, `EmptyState`, `ErrorState` Retry | Search/filter labels, keyboard row navigation | Responsive filter bar + `overflow-x-auto` | PASS |
| `/admin/customers/:customerId` | `CustomerDetailPage.tsx` | `Skeleton`, `EmptyState`, `ErrorState` Retry | Enable/Disable button + confirm `Modal` | `lg:grid-cols-3` responsive layout | PASS |
| `/admin/rules` | `RulesPage.tsx` | `Skeleton`, `EmptyState`, `ErrorState` Retry | `role="switch"` + `aria-checked`, labeled numeric inputs, inline server errors, `409` reload button | `lg:grid-cols-2` cards, `sm:grid-cols-2` params | PASS |
| `/admin/cases` | `FraudCasesPage.tsx` | `Skeleton`, `EmptyState`, `ErrorState` Retry | Filter labels, `InvestigationStatusBadge`, `FC-XXXXXX` | Responsive filters + `overflow-x-auto` | PASS |
| `/admin/cases/:caseId` | `FraudCaseDetailPage.tsx` | `Skeleton`, `EmptyState`, `ErrorState` Retry | Semantic `<dl>`, timeline lists, links to alert/customer | `lg:grid-cols-3` responsive layout | PASS |
| `/admin/audit-logs` | `AuditLogsPage.tsx` | `Skeleton`, `EmptyState`, `ErrorState` Retry | Filter labels, expandable JSON details toggle button | Responsive filter bar + `overflow-x-auto` | PASS |
| `/403`, `*` | `ForbiddenPage.tsx`, `NotFoundPage.tsx` | Static error views | Semantic heading + keyboard link home | Centered responsive layout | PASS |

---

## 3. Keyboard-Only Walkthrough Summary

1. **Login (`/login`)**: Tab from Email -> Password -> Sign in button -> Enter submits; validation errors announced via `role="alert"`.
2. **Simulator (`/customer/simulator`)**: Tab across Manual form inputs -> Submit -> Tab to Automatic controls and Fraud Scenario Run buttons.
3. **Alert Investigation (`/admin/alerts/:alertId`)**: Tab through Back link -> Refresh -> Add Note textarea -> Add Note button -> Next Status select -> Findings/Reason textarea -> Action button -> Enter opens Confirm `Modal` (focus trapped inside modal; Escape closes) -> Confirm submits.
4. **Detection Rules (`/admin/rules`)**: Tab to Classification Thresholds inputs -> Save Thresholds -> Tab to each rule's `role="switch"` toggle (Space/Enter toggles) -> Weight & parameter inputs -> Save button.
