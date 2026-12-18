# PayLink — 8-Minute Final Demo Plan

> **Prerequisites for Live Run:** Start SQL Server (`docker compose up -d sqlserver db-init`) and run the app with `SPRING_PROFILES_ACTIVE=billers,mock-billers` so the biller catalog adapters (`ElectroCo`, `AquaCo`, `TopUpNet`) and local `/mock/**` servers are active.

---

## Timeline & Script (8 Minutes)

### 0:00 – 1:00 | 1. Architecture & Database Foundation
- Show the modular-monolith package layout (`account`, `wallet`, `ledger`, `topup`, `payment`, `biller`, `reconciliation`, `audit`, `admin`, `support`, `notification`).
- Highlight [Physical ERD.puml](file:///c:/Users/DELL/IdeaProjects/PayLink/docs/diagrams/Physical%20ERD.puml) and Flyway migrations (`V1`–`V11`, `V40`–`V43`), emphasizing `INT IDENTITY` IDs, `UUID` operation IDs, `DECIMAL(18,2)`, and **no stored balance columns** on `dbo.wallets`.

### 1:00 – 2:30 | 2. Customer Registration & Wallet Top-up (Minimal UI)
- Open `http://localhost:8080/` in the browser.
- Register a new customer (`Ali Hassan`, `01012345678`, `SecretPass123`) -> `POST /api/accounts/register` (`201 Created`, `BASIC`, `0.00 EGP`).
- Submit a simulated card top-up of `500.00 EGP` with token `tok_ok` and a fixed `Idempotency-Key` -> `POST /api/wallets/me/top-ups/card`.
- Show `availableBalance = 500.00 EGP` and the `TOP_UP CREDIT` row in **Wallet Ledger History**, then replay the same `Idempotency-Key` to prove no double-credit.

### 2:30 – 4:15 | 3. End-to-End Bill Payment & Wallet Hold Capture
- Call `GET /api/v1/billers` to list active billers (`ELECTROCO`, `AQUACO`, `TOPUPNET`).
- Call `POST /api/v1/payments/inquiries` for `ELECTROCO` (`ELECTRICITY`, `100.00 EGP`) -> shows `fee = 2.50 EGP`, `totalAmount = 102.50 EGP`.
- Call `POST /api/v1/payments` with `Idempotency-Key` -> `WalletPortAdapter` reserves `102.50 EGP` via `WalletHoldService`, `ElectroCoAdapter` confirms, `captureHold` moves funds from `PAYLINK_HOLD_CLEARING` to `BILLER_CLEARING` + `FEE_INCOME` (without double-debiting the customer wallet), and `NotificationEventListener` dispatches SMS/Push after commit.
- Show `GET /api/wallets/me` (`availableBalance = 397.50 EGP`, `heldBalance = 0.00 EGP`) and `GET /api/audit` (`FINANCE` or `ADMIN` caller).

### 4:15 – 5:30 | 4. Failure / Recovery & HC-4 Concurrency
- **Definitive Refusal (`HC-3`):** Trigger an AquaCo refusal -> payment transitions to `FAILED`, `WalletPortAdapter.releaseHold` releases the hold back to `availableBalance`, and `POST /api/v1/payments/{id}/refund` returns idempotent `REFUNDED`.
- **Unknown Outcome (`HC-2`):** Explain how a >10s biller timeout transitions payment to `UNKNOWN` **without** automatic refund, scheduling 1m/5m/15m recovery retries via `UnknownPaymentRecoveryService`.
- **Concurrent Holds (`HC-4`):** Point to `WalletConcurrencyIntegrationTest` running 20 parallel `HC-4` contention rounds against SQL Server Testcontainers (`PESSIMISTIC_WRITE`) and verifying `TR_ledger_entries_immutable` blocks `UPDATE`/`DELETE`.

### 5:30 – 6:30 | 5. Swagger / OpenAPI & Role Isolation (`NFR-09`)
- Open `http://localhost:8080/swagger-ui/index.html` and `http://localhost:8080/v3/api-docs`.
- Demonstrate `FINANCE` read-only access on `GET /api/audit` vs `403 ACCESS_DENIED` on `/api/wallets/me` and `/api/admin/accounts/{id}/block`.
- *(Note: `PaymentController`, `RefundController`, `ReconciliationController`, and `BillerCatalogController` do not yet enforce `@RequireRole`; coordinate role annotations with Mazen/Amgad.)*

### 6:30 – 7:15 | 6. Docker Compose & Health Check
- Show `docker compose ps` (`paylink-sqlserver` healthy, `paylink-db-init` completed, `paylink-app` running) and `GET http://localhost:8080/actuator/health` (`{"status":"UP"}`).

### 7:15 – 8:00 | 7. CI/CD Pipeline, Tests & JaCoCo Coverage
- Show [.github/workflows/ci.yml](file:///c:/Users/DELL/IdeaProjects/PayLink/.github/workflows/ci.yml) (`mvn -B spotless:check` + `mvn -B clean verify` on Java 21) and JaCoCo coverage report (`> 90%` line coverage).
