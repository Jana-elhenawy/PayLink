# PayLink — Implemented Design Patterns

This document lists only the design patterns **actually implemented** in the current PayLink codebase, along with their exact classes and tests. Patterns planned for unmerged modules (`State` for Payment lifecycle and `Chain of Responsibility` for Fraud checks) are noted as **not yet implemented in code**.

---

## 1. Adapter Pattern
- **Problem solved:** Decouples core application services from external gateways, providers, and unmerged peer modules so implementations can be swapped without changing domain logic.
- **Where implemented:**
  - `com.paylink.topup.port.SimulatedCardGatewayPort` -> `StubSimulatedCardGatewayAdapter` (simulated card top-up gateway)
  - `com.paylink.wallet.port.WalletOperationsPort` -> `WalletHoldService` (boundary for Payment Processing)
  - `com.paylink.account.port.AccountProfilePort` -> `DatabaseAccountProfilePort` (replaces fallback stub)
  - `com.paylink.common.security.CurrentUserProvider` -> `HeaderCurrentUserProvider`
  - `com.paylink.notification.port.*` & `com.paylink.support.port.*` -> stub/fallback adapters
- **Tests:** `TopUpServiceTest`, `PayLinkContextWiringTest`, `DatabaseAccountProfilePortTest`, `StubProvidersTest`.

## 2. Factory Method Pattern
- **Problem solved:** Enforces entity invariants, required UTC timestamps, default currency (`EGP`), and initial statuses at creation time while keeping JPA `protected` constructors encapsulated.
- **Where implemented:**
  - `UserAccount.register(...)`
  - `Wallet.create(...)`
  - `WalletHold.reserve(...)`
  - `LedgerEntry.forWallet(...)` & `LedgerEntry.forSystemAccount(...)` (enforcing `wallet XOR systemAccount`)
  - `SystemAccount.create(...)`
  - `WalletTopUp.approved(...)` & `WalletTopUp.declined(...)`
  - `AuditLog.userAction(...)`, `AuditLog.systemAction(...)`, `AuditLog.financialOperation(...)`
- **Tests:** `DomainEntityFoundationTest`, `AuditLogTest`.

## 3. Strategy Pattern
- **Problem solved:** Encapsulates per-channel notification delivery behavior (`SMS` vs `PUSH`) behind a uniform interface so new channels can be added without modifying `NotificationService`.
- **Where implemented:**
  - `com.paylink.notification.port.NotificationChannelStrategy`
  - `SmsNotificationStrategy`, `PushNotificationStrategy`
- **Tests:** `NotificationServiceTest`, `Hc5SmsOutageIntegrationTest`.

## 4. Observer Pattern (Spring Domain Events)
- **Problem solved:** Separates in-transaction audit recording (`MANDATORY` propagation) from after-commit notification dispatch so notification outages never roll back committed financial operations (`ADR-002`).
- **Where implemented:**
  - Events: `PaymentCompletedEvent`, `PaymentFailedEvent`, `PaymentRefundedEvent`, `ReconciliationDiscrepancyDetectedEvent`
  - Listeners: `AuditEventListener` (`@EventListener`), `NotificationEventListener` (`@TransactionalEventListener(phase = AFTER_COMMIT)`)
- **Tests:** `AuditEventListenerTest`, `NotificationEventListenerTest`, `EventWiringTest`.

---

## Planned Patterns (Not Yet Merged in Code)
- **State Pattern (`payment/`):** Planned for the Payment Processing state machine (`Initiated -> FundsHeld -> SentToBiller -> Completed / Failed / Unknown -> Refunded`), owned by **Mazen**.
- **Chain of Responsibility (`fraud/`):** Planned for sequential limit/velocity/block checks before holding funds, owned by **Mazen**.
