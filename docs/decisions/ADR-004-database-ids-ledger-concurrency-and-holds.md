# ADR-004: Database Identifiers, Monetary Precision, Ledger-Derived Balances, Wallet Holds & Concurrency

- **Status:** Accepted
- **Stories:** US-01, US-03, US-04, US-05, HC-4, NFR-01, NFR-05

## Context

PayLink is a custodial EGP wallet and bill-payment backend. Balances must be explainable from an immutable audit/ledger trail, concurrent debits must never produce negative balances (HC-4), and external payment processing modules must correlate financial operations across `ledger_entries`, `wallet_holds`, and `audit_logs`.

## Decision

1. **Dual Identifier Strategy (`INT IDENTITY` + `UUID`):**
   - Internal primary and foreign keys (`user_account_id`, `wallet_id`, `wallet_hold_id`, `ledger_entry_id`, `system_account_id`, `top_up_id`) use `INT IDENTITY(1,1)` for compact clustered indexes and join performance.
   - Financial operation correlation (`operation_id`, `hold_operation_id`, `release_operation_id`, `capture_operation_id`, `financial_operation_id`) uses `UNIQUEIDENTIFIER` (`UUID`) so distributed/cross-module operations can correlate multiple ledger rows and one audit log without sequential ID contention.
2. **Exact Monetary Precision (`DECIMAL(18,2)` / `BigDecimal`):**
   - All monetary columns use `DECIMAL(18,2)` in SQL Server and `BigDecimal` with explicit scale validation (positive or non-negative, max 2 decimal places) in `LedgerService`. Binary floating-point types (`float`, `double`) are prohibited.
3. **Append-Only Ledger & Derived Balances:**
   - `dbo.wallets` stores **no** balance columns. `availableBalance` and `heldBalance` are derived by `LedgerService` from `dbo.ledger_entries`.
   - Every financial operation posts a zero-sum double-entry set across `Wallet` and `SystemAccount` rows (`PAYLINK_CLEARING`, `PAYLINK_HOLD_CLEARING`, `FEE_INCOME`, `BILLER_CLEARING`).
   - Immutability is enforced at both JPA (`@Immutable`, `@PreUpdate`/`@PreRemove`, no setters) and SQL Server (`TR_ledger_entries_immutable` `AFTER UPDATE, DELETE` trigger).
4. **Wallet Hold Lifecycle & No Double-Debit on Capture:**
   - `WalletHold` enforces `HELD -> RELEASED | CAPTURED` transitions with required operation IDs and timestamps (`CK_wallet_holds_status_timestamps` + filtered unique indexes preventing duplicate active holds per payment).
   - `HOLD` debits the customer wallet and credits `PAYLINK_HOLD_CLEARING`. `PAYMENT_CAPTURE` debits `PAYLINK_HOLD_CLEARING` (not the customer wallet again) and credits `BILLER_CLEARING` and `FEE_INCOME`, preventing double-debiting.
5. **Concurrency Protection (`HC-4`) & Lock Ordering:**
   - `WalletRepository` and `WalletHoldRepository` use `LockModeType.PESSIMISTIC_WRITE` (`UPDLOCK, ROWLOCK` in SQL Server) inside `@Transactional` boundaries before reading balances and inserting holds/entries.
   - Agent cash top-ups (`TopUpService.cashTopUpForCustomer`) lock both `Wallet` rows in **ascending `walletId` order** to prevent deadlocks.
   - Simulated card authorization (`SimulatedCardGatewayPort.authorize`) executes **outside** any wallet lock so external network latency never blocks concurrent wallet operations.
6. **Top-up Idempotency:**
   - `dbo.wallet_top_ups` (`V43`) enforces `UQ_wallet_top_ups_actor_idempotency` on `(initiated_by_user_id, idempotency_key)` and stores `request_hash` to reject conflicting payloads with `409 IDEMPOTENCY_CONFLICT`.

## Consequences

- Zero negative balances and zero double-charges under concurrent `HC-4` execution.
- Every ledger entry is traceable to an `operation_id` and `audit_record_id` committed in the same transaction.
