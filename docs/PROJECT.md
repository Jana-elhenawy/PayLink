# PayLink — Team Project Guide

> **Purpose:** This file is the shared working agreement for the PayLink team. It defines the project structure, ownership, development conventions, Git workflow, and definition of done so everyone works consistently.
>
> **Important:** The approved PayLink SRS and instructor decisions are the source of truth. If this guide conflicts with the SRS, follow the SRS and update this file through a team decision.

---

## 1. Project Overview

**PayLink** is a digital wallet and bill-payment backend system.

The backend is built with **Java / Spring Boot** and uses **Microsoft SQL Server** for persistent data. The development environment uses **Docker Compose**.

The system supports wallet operations, bill inquiry and payment, payment processing, biller integrations, notifications, support/admin operations, auditing, and reconciliation.

### Main engineering principles

- Keep business logic out of controllers.
- Keep responsibilities separated by feature/domain.
- Use clear interfaces between team-owned modules.
- Use database transactions for financial operations.
- Use `BigDecimal` for money; do not use `float` or `double`.
- Validate input at system boundaries and enforce business rules in the domain/service layer.
- Do not log passwords, tokens, or sensitive payment data.
- Add tests for business rules and failure scenarios, not only happy paths.
- Do not change another member's module without coordinating with its owner.

---

## 2. Team Responsibilities and Ownership

Each member is the primary owner of the areas below. Ownership means implementing, testing, documenting, and reviewing changes in that area. It does not prevent other members from contributing after coordination.

| Team member | Main ownership | Expected deliverables |
|---|---|---|
| **Jana** | Wallet and database | Wallet balance operations, ledger, holds, top-up flow, database entities and relationships, migrations |
| **Shrouk** | Notifications, support, and administration | Notification delivery and retries, support/admin operations, account blocking/unblocking, audit logging |
| **Amgad** | Biller integrations | Biller adapters and integrations, mock billers, callback handling, timeout/refusal handling, ElectroCo API v2 changes |
| **Mazen** | Payment processing and financial controls | Payment orchestration and lifecycle, idempotency, fee calculation, agent commission, fraud/limit checks, refunds, reconciliation |

### Shared responsibilities

All members are responsible for:

- Following the agreed package and naming conventions.
- Writing and maintaining tests for their own business logic.
- Updating API and technical documentation when behavior changes.
- Reviewing pull requests that affect their module or shared interfaces.
- Communicating interface changes before merging them.
- Keeping the project buildable and runnable.
- Helping investigate cross-module integration failures.

### Module boundaries

- **Payment Processing (Mazen)** coordinates the payment flow. It should call wallet and biller interfaces rather than directly implementing their internals.
- **Wallet and Database (Jana)** owns balance changes, holds, ledger persistence, and the database implementation behind the agreed wallet interface.
- **Biller Integrations (Amgad)** owns communication with external/mock billers and exposes a consistent internal integration interface.
- **Notifications / Support / Administration (Shrouk)** reacts to payment/account events and owns notification, support, and administration behavior.

Agree on method names, request/response DTOs, and error contracts before depending on another member's unfinished implementation.

---

## 3. Suggested Repository Structure

Use the existing repository structure where it already works. Do not move or rename existing files just to match this example without team agreement.

```text
PayLink/
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── .../
│   │   │       ├── config/
│   │   │       ├── common/
│   │   │       ├── account/
│   │   │       ├── wallet/
│   │   │       ├── bill/
│   │   │       ├── payment/
│   │   │       ├── biller/
│   │   │       ├── notification/
│   │   │       ├── support/
│   │   │       ├── admin/
│   │   │       ├── audit/
│   │   │       └── reconciliation/
│   │   └── resources/
│   │       ├── application.yml
│   │       └── db/
│   │           └── migration/
│   └── test/
│       └── java/
│           └── .../       # Mirror the main package structure
├── docs/
│   ├── diagrams/
│   ├── api/
│   ├── decisions/
│   └── testing/
├── scripts/
├── docker-compose.yml
├── Dockerfile
├── .env.example
├── .gitignore
├── README.md
└── PROJECT.md
```

### Package guidance

Within a feature package, group related code consistently. For example:

```text
payment/
├── controller/
├── service/
├── strategy/
├── state/
├── model/
├── dto/
├── repository/
└── exception/
```

Only create subpackages that are actually needed. Avoid empty packages and avoid creating a separate package for every class.

---

## 4. Shared Domain Rules

These rules are important for integration. Verify their exact values and wording against the approved SRS before implementation.

### Payment lifecycle

The payment lifecycle includes:

`Initiated → FundsHeld → SentToBiller → Completed / Failed / Unknown`

Other relevant states include `Rejected` and `Refunded`.

- `Completed`, `Rejected`, and `Refunded` are final states.
- `Unknown` means the biller outcome is not yet known. It is **not** the same as `Failed`.
- Never automatically refund a payment merely because its status is `Unknown`.
- A TopUpNet `ACCEPTED` response means the request is pending; it does not mean the payment is `Completed`.
- A definitive biller failure may allow the held funds to be released/refunded according to the agreed flow.
- Every state transition must be validated and persisted consistently.

### Financial and fraud rules

The current SRS-derived values recorded by the team are:

| Rule | Value |
|---|---:|
| Basic daily wallet limit | 5,000 EGP |
| Verified daily wallet limit | 30,000 EGP |
| Minimum bill payment | 5 EGP |
| Maximum bill payment | 10,000 EGP |
| Electricity / water service fee | 2.50 EGP |
| Mobile top-up fee | 1.5%, minimum 1 EGP |
| Internet fee for amount ≤ 200 EGP | 2 EGP |
| Internet fee for amount > 200 EGP | 4 EGP |
| Agent commission | 40% of service fee |
| Velocity threshold | More than 5 payments within 60 seconds |
| Velocity block duration | 10 minutes |
| Biller timeout | 10 seconds |
| Unknown-status retry/check schedule | 1, 5, and 15 minutes; up to 3 retries |

Promotional fee rules may set the service fee to zero when an applicable promotion is active. Confirm eligibility and calculation order from the SRS.

**Money representation:** use `BigDecimal` and an explicit rounding policy. Never use binary floating-point types for monetary values.

### Cross-module responsibilities for critical cases

- **Concurrent payments / insufficient balance:** Payment Processing coordinates the attempt; Wallet owns atomic balance/hold protection. Both modules need integration tests.
- **Biller timeout / unknown outcome:** Biller Integration reports the outcome accurately; Payment Processing applies the lifecycle rules and schedules the appropriate status check/retry.
- **Refund:** Payment Processing decides when a refund/release is valid; Wallet performs the financial balance/ledger operation; Audit records the operation.
- **Reconciliation:** Payment Processing coordinates comparison of internal payment records with biller outcomes; discrepancies must be recorded for investigation.

---

## 5. API and Integration Contract

Before one module calls another, agree on the following and document it under `docs/api/`:

1. Endpoint or service method name.
2. Request DTO fields and validation rules.
3. Response DTO fields.
4. Possible business errors and technical errors.
5. Transaction/consistency expectations.
6. Whether the operation is synchronous or asynchronous.
7. Idempotency behavior, if relevant.
8. Event/callback behavior, if relevant.

### API conventions

- Use DTOs at API boundaries; do not expose persistence entities directly.
- Use consistent HTTP status codes and a consistent error response structure.
- Validate required fields and formats.
- Keep controllers thin; delegate business logic to services.
- Document authentication and authorization requirements.
- Never return stack traces or internal secrets to clients.

Example error response shape (adapt to the team's existing API standard):

```json
{
  "timestamp": "2026-01-01T12:00:00Z",
  "status": 400,
  "code": "INVALID_PAYMENT_AMOUNT",
  "message": "The payment amount is outside the allowed range."
}
```

---

## 6. Java and Spring Boot Conventions

- Use meaningful class, method, and variable names.
- Use `PascalCase` for classes and `camelCase` for methods/variables.
- Keep one public top-level class per Java file.
- Prefer constructor injection over field injection.
- Use interfaces where they create a useful boundary, not automatically for every class.
- Keep controllers, services, repositories, DTOs, and entities in their agreed roles.
- Use `@Transactional` at the service boundary for operations that must succeed or fail together.
- Do not swallow exceptions. Translate them into meaningful domain/API errors.
- Avoid duplicated business rules; put shared rules in one agreed location.
- Keep configuration and secrets outside source code.

---

## 7. Database and Migration Rules

- Jana coordinates database schema and migration conventions.
- Every schema change must have a versioned migration.
- Do not rely on manual database changes that are absent from migrations.
- Coordinate entity/column changes with every module that uses them.
- Add appropriate constraints and indexes for integrity and query needs.
- Financial operations must preserve consistency between payment records, wallet holds/balances, and ledger entries.
- Test migrations against a clean database and the team's normal Docker environment.
- Never commit real credentials or production data.

---

## 8. Git Workflow

### Branch naming

Create a separate branch for each task:

```text
feature/<short-description>
fix/<short-description>
docs/<short-description>
test/<short-description>
```

Examples:

```text
feature/payment-idempotency
feature/wallet-hold
fix/biller-timeout-handling
docs/payment-api
test/payment-lifecycle
```

### Commit messages

Use short, meaningful messages:

```text
feat: add payment idempotency handling
fix: prevent refund for unknown payment status
test: add wallet concurrent payment tests
docs: document biller callback contract
```

### Pull request process

1. Pull the latest agreed base branch.
2. Create a task branch.
3. Make a focused change; avoid unrelated formatting or refactoring.
4. Run the relevant tests and the project build.
5. Update documentation if behavior or interfaces changed.
6. Push the branch and open a pull request.
7. Explain what changed, why, and how it was tested.
8. Request review from the affected module owner.
9. Resolve review comments and confirm CI passes.
10. Merge only through the team's agreed review process.

Do not commit directly to the protected `main` branch.

---

## 9. Testing Strategy

Tests should cover normal behavior, validation failures, boundary values, and failure/recovery scenarios.

| Test level | What it verifies | Examples |
|---|---|---|
| Unit tests | A class or business rule in isolation | Fee calculation, lifecycle transition validation, velocity rule |
| Repository tests | Persistence behavior | Payment lookup, ledger records, migration compatibility |
| Integration tests | Multiple modules working together | Payment + wallet hold, payment + mock biller, callback processing |
| API tests | Endpoint contract and security | Invalid request, unauthorized access, consistent error response |
| End-to-end tests | Complete user/business flow | Successful bill payment, definitive failure, unknown biller outcome |

### Minimum scenarios to consider

- Duplicate request with the same idempotency key.
- Same key with a different request payload.
- Insufficient wallet balance.
- Two concurrent payments competing for the same balance.
- Payment amount below minimum or above maximum.
- Basic and verified daily limit boundaries.
- Velocity threshold and temporary block.
- Each biller success and failure response.
- Biller timeout resulting in `Unknown`.
- Delayed callback and duplicate callback.
- `ACCEPTED` response remaining pending.
- Refund only after a valid definitive outcome.
- Reconciliation mismatch.
- Notification failure and retry behavior.

The team target is **more than 70% coverage of domain/business logic**, as stated in the task plan. Coverage percentage does not replace meaningful assertions.

---

## 10. Design Patterns

Use patterns only where they solve a real design problem. Keep pattern implementations consistent with the agreed architecture and assignment requirements.

Potential applications to discuss as a team:

| Pattern | Possible PayLink use |
|---|---|
| State | Payment lifecycle behavior and allowed transitions |
| Strategy | Different service-fee calculation rules |
| Chain of Responsibility | Sequential payment validation and fraud checks |
| Observer | Payment events consumed by notifications and audit |
| Adapter | Standard interface for different biller APIs |
| Factory Method / Factory | Creating the appropriate integration or strategy implementation |

The module owner should coordinate pattern choices with the team before introducing a new abstraction.

---

## 11. Documentation Requirements

Keep documentation in `docs/`:

- `docs/diagrams/` — current UML and architecture diagrams.
- `docs/api/` — endpoint and internal integration contracts.
- `docs/decisions/` — Architecture Decision Records (ADRs).
- `docs/testing/` — test plans, scenarios, and test evidence.

Update the root `README.md` with:

- Project description and prerequisites.
- How to configure environment variables.
- How to run with Docker Compose.
- How to run locally from the IDE.
- How to run tests.
- Main API documentation location.
- Known limitations or setup notes.

Never put real passwords, API keys, tokens, or private connection strings in documentation. Use `.env.example` with placeholder values.

---

## 12. Definition of Done

A task is complete only when all applicable items are satisfied:

- [ ] Implementation matches the approved SRS and agreed module contract.
- [ ] Code follows the team's conventions and module boundaries.
- [ ] Relevant unit and/or integration tests are added and pass.
- [ ] Failure cases and important boundary conditions are handled.
- [ ] No secrets or sensitive data are committed or logged.
- [ ] API, diagram, or technical documentation is updated when needed.
- [ ] The application builds successfully.
- [ ] Docker Compose/local run instructions remain valid.
- [ ] Pull request has been reviewed and approved by the relevant owner.
- [ ] CI checks pass.

---

## 13. Team Decisions to Confirm

Complete these together before parallel implementation:

- [ ] Confirm the exact base branch and branch protection rules.
- [ ] Confirm the final root Java package name.
- [ ] Confirm the feature/package structure against the current repository.
- [ ] Agree on shared DTOs and error response format.
- [ ] Agree on payment event names and callback contracts.
- [ ] Agree on transaction boundaries between payment and wallet operations.
- [ ] Agree on the authoritative source for configuration and environment variables.
- [ ] Confirm the SRS values and any instructor/team decisions that supersede them.
- [ ] Assign reviewers for cross-module changes.

---

## 14. Change Log

| Date | Change | Updated by |
|---|---|---|
| YYYY-MM-DD | Initial team working agreement | Team |

