# PayLink — 8-Minute Final Demo Plan

> **Note:** All steps below use endpoints and UI features verified in the current repository. Because Mazen's Payment Processing and Amgad's Biller Catalog REST controllers are not yet merged, Step 3/4 demonstrate the **WalletHold & Ledger** lifecycle via `WalletOperationsPort` / `WalletConcurrencyIntegrationTest` and show the minimal UI's live integration-status handling.

---

## Timeline & Script (8 Minutes)

### 0:00 – 1:00 | 1. Architecture & Database Foundation
- Show the modular-monolith package layout (`account`, `wallet`, `ledger`, `topup`, `audit`, `admin`, `support`, `notification`).
- Highlight [Physical ERD.puml](file:///c:/Users/DELL/IdeaProjects/PayLink/docs/diagrams/Physical%20ERD.puml) and Flyway migrations (`V1`–`V6`, `V40`–`V43`), emphasizing `INT IDENTITY` IDs, `UUID` operation IDs, `DECIMAL(18,2)`, and **no stored balance columns** on `dbo.wallets`.

### 1:00 – 2:30 | 2. Customer Registration & Wallet Balance (Minimal UI)
- Open `http://localhost:8080/` in the browser.
- Register a new customer (`Ali Hassan`, `01012345678`, `SecretPass123`) -> calls `POST /api/accounts/register`.
- Show `201 Created` response: `verificationLevel = BASIC`, `availableBalance = 0.00 EGP`, `heldBalance = 0.00 EGP`, and no password hash returned.

### 2:30 – 4:00 | 3. Wallet Top-up & Idempotency (Minimal UI)
- Submit a simulated card top-up of `500.00 EGP` with token `tok_ok` and a fixed `Idempotency-Key` -> calls `POST /api/wallets/me/top-ups/card`.
- Show `availableBalance = 500.00 EGP` and the new `TOP_UP CREDIT` row in the **Wallet Ledger History** table with its `operationId`.
- Submit the **same** `Idempotency-Key` and payload again -> balance stays `500.00 EGP` (no double credit).
- Submit a declined token `tok_decline` -> returns `422 CARD_DECLINED`, balance unchanged.

### 4:00 – 5:15 | 4. Wallet Holds, Concurrency (`HC-4`) & Ledger Traceability
- Explain how `WalletHoldService` (`WalletOperationsPort`) performs `reserveHold`, `releaseHold` (on definitive biller failure), and `captureHold` (no double-debit of customer wallet, zero-sum across `PAYLINK_HOLD_CLEARING`, `BILLER_CLEARING`, `FEE_INCOME`, and agent wallet).
- Point to `WalletConcurrencyIntegrationTest` running 20 parallel `HC-4` contention rounds against SQL Server Testcontainers and verifying `TR_ledger_entries_immutable` blocks `UPDATE`/`DELETE`.
- *(In the Minimal UI, click **Load Active Billers** to show live `404` handling while awaiting Amgad/Mazen's module merge.)*

### 5:15 – 6:15 | 5. Swagger / OpenAPI & Role Isolation (`NFR-09`)
- Open `http://localhost:8080/swagger-ui/index.html` and `http://localhost:8080/v3/api-docs`.
- Show all 7 module groups (`Accounts`, `Wallets`, `Top-ups`, `Audit`, `Admin`, `Support`, `Notifications`) and `CallerIdAuth` (`X-Caller-Id`).
- Demonstrate `FINANCE` read-only access on `GET /api/audit` vs `403 ACCESS_DENIED` on `/api/wallets/me` and `/api/admin/accounts/{id}/block`.

### 6:15 – 7:15 | 6. Docker Compose & SQL Server
- Run `docker compose ps` showing `paylink-sqlserver` (healthy) and `paylink-db-init` / `paylink-app`, plus `GET http://localhost:8080/actuator/health` (`{"status":"UP"}`).

### 7:15 – 8:00 | 7. CI/CD Pipeline, Tests & JaCoCo Coverage
- Show [.github/workflows/ci.yml](file:///c:/Users/DELL/.github/workflows/ci.yml) (`spotless:check` + `mvn -B clean verify` on Java 21).
- Show `mvn spotless:apply verify` results (`143` tests passing, `0` failures, `90.67%` line coverage in JaCoCo).
