# JMeter Load & Concurrency Test Plan (`T6-010`)

## Plan File
- `tests/jmeter/fraud-detection-load-plan.jmx`

## Scenarios Covered
1. **`setUp` Thread Group:** Discovers an allowed location from `GET /api/v1/reference/locations` and registers a shared customer (`jmeter.shared.<timestamp>@example.test`) for concurrency testing.
2. **`TG1 - Unique Customers Flow`:** Each virtual user registers its own unique customer, logs in, and loops `loops` times executing `POST /api/v1/customer/transactions` and `GET /api/v1/customer/transactions`.
3. **`TG2 - Same-Customer Concurrency Flow`:** Multiple threads log in as the shared customer and concurrently execute `POST /api/v1/customer/transactions` and `GET /api/v1/customer/transactions` to exercise PostgreSQL per-customer advisory locking (`TECH_RULES §8`).

## Parameters (`-J<key>=<value>`)
| Parameter | Default | Description |
|---|---|---|
| `protocol` | `http` | Target protocol |
| `host` | `localhost` | Backend hostname |
| `port` | `8080` | Backend port |
| `uniqueUsers` | `10` | Virtual users in TG1 (unique customers) |
| `rampUp` | `5` | Ramp-up seconds for TG1 |
| `loops` | `3` | Iterations per user in TG1 |
| `sameCustomerThreads` | `5` | Concurrent threads in TG2 (same customer) |
| `sameCustomerLoops` | `3` | Iterations per thread in TG2 |
| `customerPassword` | `TestPassword123!` | Test-only synthetic password |

## Non-GUI Execution
```bash
jmeter -n -t tests/jmeter/fraud-detection-load-plan.jmx \
  -Jhost=localhost -Jport=8080 -JuniqueUsers=10 -JrampUp=5 -Jloops=3 \
  -JsameCustomerThreads=5 -JsameCustomerLoops=3 \
  -l docs/evidence/jmeter-results.jtl
```

## Data Setup & Cleanup
- **Setup:** Fully self-contained; `setUp` and `TG1` generate timestamp/nano-suffixed synthetic emails (`jmeter.*@example.test`), so repeated runs never collide with existing accounts.
- **Cleanup (local `frauddb`):** Remove synthetic JMeter users and cascading customer/transaction rows when resetting local dev data:
  ```sql
  DELETE FROM users WHERE email LIKE 'jmeter.%@example.test';
  ```
