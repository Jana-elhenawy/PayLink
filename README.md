# PayLink — Digital Wallet & Bill Payment Backend

PayLink is a modular-monolith digital wallet and bill-payment backend for Egypt built with **Java 21**, **Spring Boot 3.5.7**, **Microsoft SQL Server 2022**, **Flyway**, and **Docker Compose**.

---

## 1. Business Objectives

- **Correctness with money (`BO-1`, `NFR-01`):** No double charges, no negative wallet balances, and no charges for undelivered payments.
- **Extensibility (`BO-2`, `NFR-04`):** Isolate external biller protocols behind adapters so adding or updating a biller stays local.
- **Throughput & Resilience (`BO-3`, `NFR-02`, `NFR-03`):** Handle peak bill-payment traffic and isolate biller/notification outages.
- **Accountability (`BO-5`, `NFR-05`):** Every financial movement produces immutable ledger entries linked to an atomic audit record via a UUID `operation_id`.

---

## 2. Technology Stack

- **Language & Runtime:** Java 21 (Eclipse Temurin)
- **Framework:** Spring Boot 3.5.7 (`spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-actuator`)
- **Database & Migrations:** Microsoft SQL Server 2022, Flyway (`flyway-core`, `flyway-sqlserver`), Hibernate (`ddl-auto: validate`)
- **API Documentation:** Springdoc OpenAPI (`springdoc-openapi-starter-webmvc-ui` 2.8.6)
- **Code Quality & Coverage:** Spotless (`google-java-format`), JaCoCo (`0.8.12`)
- **Testing:** JUnit 5, Mockito, Spring MockMvc, Testcontainers (`mssqlserver`)
- **Containerization & CI:** Docker, Docker Compose, GitHub Actions

---

## 3. Architecture Overview (Modular Monolith)

PayLink is structured as a **modular monolith** in a single Spring Boot application and SQL Server database, with strict package boundaries and port interfaces between team-owned modules:

```text
src/main/java/com/paylink/
├── account/        # Customer registration (US-01), verification upgrade (US-02), AccountProfilePort
├── admin/          # Support account block/unblock (US-21)
├── audit/          # Immutable audit log service, listener, and read-only API (US-25)
├── common/         # GlobalExceptionHandler, OpenApiConfig, HeaderCurrentUserProvider, @RequireRole
├── domain/         # Shared JPA entities & enums (UserAccount, Wallet, WalletHold, LedgerEntry, SystemAccount)
├── ledger/         # LedgerService (double-entry zero-sum postings, ledger-derived balances)
├── notification/   # SMS/Push notification persistence & DB-backed retry scheduler (US-22, US-23)
├── payment/        # Domain events (PaymentCompletedEvent, PaymentFailedEvent, PaymentRefundedEvent)
├── reconciliation/ # Discrepancy event/model types
├── support/        # Support payment history & search API (US-20)
├── topup/          # Simulated card & agent cash top-up flows with idempotency (US-04)
└── wallet/         # WalletQueryService, WalletHoldService, WalletOperationsPort (US-03, HC-4)
```

---

## 4. Team Responsibilities & Ownership

| Team Member | Assigned Modules & Deliverables |
|---|---|
| **Jana** | Accounts & Wallet, Ledger, Wallet Holds, Top-up, Shared Database Foundation (`V1`–`V6`, `V43`), Minimal Web UI, README & Demo |
| **Shrouk** | Notifications (`V41`–`V42`), Support Payment Search, Account Block/Unblock, Immutable Audit Log (`V40`), Temporary Role Guard |
| **Mazen** | Payment Processing lifecycle, Idempotency, Fees & Commissions, Fraud/Limit Checks, Refunds, Reconciliation |
| **Amgad** | Biller Catalog, Biller Integration adapters, Mock billers, Callbacks, ElectroCo API v2 |

---

## 5. Implemented Features

- **Customer Registration & Verification (`US-01`, `US-02`):** `POST /api/accounts/register` (PBKDF2-HMAC-SHA256 password hashing, Egyptian mobile validation, automatic `0.00` EGP wallet creation) and `POST /api/admin/accounts/{userId}/verify` (`ADMIN`).
- **Ledger-Derived Wallet Balances & History (`US-03`, `US-05`):** `GET /api/wallets/me` and `GET /api/wallets/me/transactions` compute `availableBalance` and `heldBalance` strictly from immutable `dbo.ledger_entries` (never stored balance columns).
- **Wallet Holds (`WalletOperationsPort`, `HC-4`):** Atomic `reserveHold`, `releaseHold`, and `captureHold` using SQL Server pessimistic write locks (`LockModeType.PESSIMISTIC_WRITE`).
- **Wallet Top-ups (`US-04`):** Simulated card top-up (`POST /api/wallets/me/top-ups/card`) and deadlock-free ordered dual-wallet agent cash top-up (`POST /api/agent/top-ups/cash`) with DB-enforced idempotency (`UQ_wallet_top_ups_actor_idempotency`).
- **Audit, Support, Admin & Notifications (`US-20`–`US-25`):** Immutable audit trail (`GET /api/audit`), account block/unblock (`POST /api/admin/accounts/{userId}/block|unblock`), support payment/notification inspection, and DB-backed notification retries.
- **Minimal Web Client:** Lightweight static HTML/JS dashboard served at `http://localhost:8080/` (`src/main/resources/static/index.html`).

---

## 6. Database Design, ERD & Flyway Strategy

- **Physical ERD:** See [docs/diagrams/Physical ERD.puml](docs/diagrams/Physical%20ERD.puml).
- **Key Entities:** `dbo.user_accounts` (`V1`), `dbo.wallets` (`V2`), `dbo.ledger_entries` (`V3` + `V6` + trigger `TR_ledger_entries_immutable`), `dbo.wallet_holds` (`V4`), `dbo.system_accounts` (`V5`), `dbo.audit_logs` (`V40` + trigger `TR_audit_logs_immutable`), `dbo.notifications` (`V41`), `dbo.notification_attempts` (`V42`), and `dbo.wallet_top_ups` (`V43`).
- **Identifier & Precision Rules:** Internal primary/foreign keys use `INT IDENTITY(1,1)`; financial operations use `UNIQUEIDENTIFIER` (`UUID`); monetary values use `DECIMAL(18,2)` / `BigDecimal`.
- **Flyway Strategy:** Flyway is the single schema source of truth (`spring.jpa.hibernate.ddl-auto=validate`, `baseline-on-migrate=false`). Committed migrations (`V1`–`V6`, `V40`–`V43`) are never rewritten; all schema evolutions use forward-only migrations.

---

## 7. Authentication & Authorization

PayLink uses a server-resolved role guard (`RoleAuthorizationInterceptor` + `@RequireRole`) backed by `HeaderCurrentUserProvider`:
- Clients pass `X-Caller-Id: <userId>`.
- `HeaderCurrentUserProvider` resolves `AccountRole` (`CUSTOMER`, `AGENT`, `SUPPORT`, `ADMIN`, `FINANCE`) server-side from `dbo.user_accounts` (client-supplied role headers are ignored).
- `FINANCE` is strictly read-only on `GET /api/audit` and is denied `ADMIN`, `SUPPORT`, `WALLET`, and `TOPUP` operations.
- Missing/invalid `X-Caller-Id` returns `401 AUTHENTICATION_REQUIRED`; insufficient role or cross-customer access returns `403 ACCESS_DENIED`.

---

## 8. API Documentation (Swagger / OpenAPI)

- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`
- **Module Groups:** `Accounts`, `Wallets`, `Top-ups`, `Audit`, `Admin`, `Support`, `Notifications`
- **API Contracts:** See [docs/api/audit-notification-support-admin.md](docs/api/audit-notification-support-admin.md)

---

## 9. Prerequisites & Environment Variables

### Prerequisites
- Java 21 (JDK 21)
- Maven 3.9+ (or IntelliJ IDEA bundled Maven)
- Docker Desktop (required for Docker Compose and Testcontainers SQL Server integration tests)

### Environment Variables (`.env.example`)
Copy `.env.example` to `.env` and set a strong SQL Server password:
```ini
SA_PASSWORD=YourStrongPassword2026!
```
Optional overrides in `application.yml`: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SERVER_PORT` (default `8080`). Never commit `.env` or real credentials.

---

## 10. Running Locally & With Docker Compose

### Option A — Docker Compose (Full Stack)
1. Create `.env` from `.env.example` and set `SA_PASSWORD`.
2. Initialize SQL Server and the `PayLink` database (runs `docker/mssql/init/01-create-paylink-db.sql`):
   ```bash
   docker compose up -d sqlserver db-init
   ```
3. Build and start the application:
   ```bash
   docker compose up -d --build app
   ```
4. Verify health:
   ```bash
   curl http://localhost:8080/actuator/health
   ```

> **Volume Safety:** Do **not** delete Docker volumes automatically. `sqlserver_data` preserves database state across restarts.

### Option B — Local Run (IntelliJ IDEA / Maven) with Docker SQL Server
1. Start only SQL Server:
   ```bash
   docker compose up -d sqlserver db-init
   ```
2. Run `PayLinkApplication` in IntelliJ IDEA (or via Maven):
   ```bash
   mvn spring-boot:run
   ```
3. Open `http://localhost:8080/` (Minimal UI) or `http://localhost:8080/swagger-ui/index.html` (Swagger UI).

---

## 11. Testing, Formatting, Coverage & CI/CD

- **Code Formatting (Spotless):**
  ```bash
  mvn spotless:check
  ```
- **Full Verification (Unit + MockMvc + SQL Server Testcontainers + Spotless + JaCoCo):**
  *(Requires Docker Desktop running)*
  ```bash
  mvn clean verify
  ```
- **Unit & MockMvc Tests Only (without Docker):**
  ```bash
  mvn test "-Dtest=!PayLinkApplicationTests,!WalletConcurrencyIntegrationTest"
  ```
- **JaCoCo Coverage Report:** Generated at `target/site/jacoco/index.html` after `mvn verify` (exceeds the 70% domain/business logic target).
- **GitHub Actions CI:** Defined in [.github/workflows/ci.yml](.github/workflows/ci.yml) — runs on pushes/PRs to `main` and `phase-*` tags (`mvn -B spotless:check` and `mvn -B clean verify` on Java 21).
- **Deployment & Rollback Guide:** See [docs/deployment-and-rollback.md](docs/deployment-and-rollback.md).

---

## 12. Design Patterns, ADRs & Demo Guide

- **Design Patterns:** See [docs/design-patterns.md](docs/design-patterns.md).
- **Architecture Decision Records:** `docs/decisions/ADR-001` through `ADR-004`.
- **8-Minute Demo Script:** See [docs/demo/8-minute-demo-plan.md](docs/demo/8-minute-demo-plan.md).

---

## 13. Known Limitations

- Payment Processing (`Mazen`) and Biller Catalog/Integration (`Amgad`) REST controllers are not yet merged into this repository; the minimal UI shows an integration status notice when those endpoints return `404`.
- Authentication currently uses the temporary `X-Caller-Id` header guard (`ADR-003`) pending a full JWT/token login flow.
