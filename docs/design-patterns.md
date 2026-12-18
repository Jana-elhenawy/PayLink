# PayLink — Implemented Design Patterns

This document lists only the design patterns **actually implemented** in the PayLink codebase, along with their exact classes and tests.

---

## 1. Adapter Pattern
- **Problem solved:** Decouples core application services from external gateways, biller protocols, and module boundaries so implementations can be swapped without changing domain logic.
- **Where implemented:**
  - `com.paylink.payment.port.WalletPort` -> `WalletPortAdapter` -> `WalletOperationsPort` (`WalletHoldService`)
  - `com.paylink.payment.port.BillerPort` -> `BillerIntegrationService` -> `ElectroCoAdapter` (REST/JSON v2), `AquaCoAdapter` (SOAP/XML), `TopUpNetAdapter` (async HTTP)
  - `com.paylink.topup.port.SimulatedCardGatewayPort` -> `StubSimulatedCardGatewayAdapter`
  - `com.paylink.account.port.AccountProfilePort` -> `DatabaseAccountProfilePort`
  - `com.paylink.common.security.CurrentUserProvider` -> `HeaderCurrentUserProvider`
  - `com.paylink.support.port.*`, `com.paylink.admin.port.*`, `com.paylink.notification.port.*` -> JDBC & stub adapters
- **Tests:** `WalletPortAdapterTest`, `BillerIntegrationServiceTest`, `ElectroCoAdapterTest`, `AquaCoAdapterTest`, `TopUpNetAdapterTest`, `TopUpServiceTest`, `PayLinkContextWiringTest`.

## 2. Factory Method & Abstract Factory Patterns
- **Problem solved:** Enforces entity invariants, required UTC timestamps, default currency (`EGP`), and initial statuses at creation time, and resolves biller adapters dynamically by `providerCode`.
- **Where implemented:**
  - `UserAccount.register(...)`, `Wallet.create(...)`, `WalletHold.reserve(...)`, `LedgerEntry.forWallet(...)`, `LedgerEntry.forSystemAccount(...)`, `SystemAccount.create(...)`, `WalletTopUp.approved(...)`, `WalletTopUp.declined(...)`, `AuditLog.*`, `Payment.initiate(...)`
  - `com.paylink.biller.factory.BillerAdapterFactory`
- **Tests:** `DomainEntityFoundationTest`, `AuditLogTest`, `BillerAdapterFactoryTest`.

## 3. Strategy Pattern
- **Problem solved:** Encapsulates interchangeable algorithms (notification delivery channels and biller-category service fee calculations) behind uniform interfaces.
- **Where implemented:**
  - `com.paylink.notification.port.NotificationChannelStrategy` -> `SmsNotificationStrategy`, `PushNotificationStrategy`
  - `com.paylink.payment.fee.FeeStrategy` -> `UtilityFeeStrategy` (2.50 EGP), `MobileTopUpFeeStrategy` (1.5%, min 1.00 EGP), `InternetFeeStrategy` (2.00 EGP <= 200 EGP, 4.00 EGP > 200 EGP), coordinated by `FeeStrategyRegistry` and `ServiceFeeCalculationService`
- **Tests:** `NotificationServiceTest`, `Hc5SmsOutageIntegrationTest`, `ServiceFeeCalculationServiceTest`.

## 4. Observer Pattern (Spring Domain Events)
- **Problem solved:** Separates in-transaction audit recording (`MANDATORY` propagation) from after-commit notification dispatch so notification outages never roll back committed financial operations (`ADR-002`).
- **Where implemented:**
  - Events: `PaymentCompletedEvent`, `PaymentFailedEvent`, `PaymentRefundedEvent`, `ReconciliationDiscrepancyDetectedEvent`
  - Listeners: `AuditEventListener` (`@EventListener`), `NotificationEventListener` (`@TransactionalEventListener(phase = AFTER_COMMIT)`)
- **Tests:** `AuditEventListenerTest`, `NotificationEventListenerTest`, `EventWiringTest`, `PaymentServiceDomainEventsTest`.

## 5. State Pattern
- **Problem solved:** Enforces valid payment lifecycle transitions (`INITIATED -> FUNDS_HELD -> SENT_TO_BILLER -> COMPLETED | FAILED | UNKNOWN -> REFUNDED`, plus `REJECTED`) and prevents illegal transitions (such as refunding an `UNKNOWN` payment).
- **Where implemented:**
  - `com.paylink.payment.state.PaymentState`, `AbstractPaymentState`, `PaymentStateFactory`, `InitiatedState`, `FundsHeldState`, `SentToBillerState`, `CompletedState`, `FailedState`, `UnknownState`, `RefundedState`, `RejectedState`
- **Tests:** `PaymentStateMachineTest`, `RefundServiceTest`.

## 6. Chain of Responsibility Pattern
- **Problem solved:** Executes ordered pre-hold financial and fraud checks sequentially so the first failing rule rejects the payment before funds are held.
- **Where implemented:**
  - `com.paylink.payment.fraud.PaymentValidationChain` & `PaymentValidationHandler`
  - Ordered handlers: `BlockedAccountHandler` (`@Order(10)`), `SinglePaymentLimitHandler` (`@Order(20)`), `DailyLimitHandler` (`@Order(30)`), `VelocityFraudHandler` (`@Order(40)`)
- **Tests:** `PaymentValidationChainTest`, `BlockedAccountHandlerTest`, `SinglePaymentLimitHandlerTest`, `DailyLimitHandlerTest`, `VelocityFraudHandlerTest`.
