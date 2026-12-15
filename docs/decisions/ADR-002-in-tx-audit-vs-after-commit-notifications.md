# ADR-002: Synchronous In-Transaction Audit vs. After-Commit Notifications

- **Status:** Accepted
- **Stories:** US-22, US-25, HC-5, NFR-05

## Context

SRS AC-25.8 requires that every financial operation's ledger entries and audit record commit or roll back together in the same atomic database transaction. Conversely, AC-22.4 and HC-5 require that a notification provider outage never rolls back a completed payment or alters the ledger, and that notifications are never sent for transactions that roll back.

## Decision

We apply the **Observer Pattern** via Spring application events with distinct transactional phases:

1. **Synchronous In-Transaction Audit (`AuditEventListener`):**
   - `AuditEventListener` (`com.paylink.audit.listener.AuditEventListener`) uses synchronous `@EventListener` for `PaymentCompletedEvent`, `PaymentFailedEvent`, `PaymentRefundedEvent`, and `ReconciliationDiscrepancyDetectedEvent`.
   - It invokes `AuditService.record(...)` (`com.paylink.audit.service.AuditService`), which is annotated with `@Transactional(propagation = Propagation.MANDATORY)` so it always joins the publisher's active transaction.
   - `AuditLog` (`com.paylink.audit.model.AuditLog`) uses a **Builder** (`AuditLog.Builder`) and **Factory methods** (`AuditLog.userAction`, `AuditLog.systemAction`, `AuditLog.financialOperation`) to construct immutable audit records; database immutability is enforced by trigger `TR_audit_logs_immutable` (`V40__create_audit_logs.sql`) and an append-only `AuditLogRepository`.
2. **After-Commit Notifications (`NotificationEventListener`):**
   - `NotificationEventListener` (`com.paylink.notification.listener.NotificationEventListener`) uses `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` (with `fallbackExecution = false`) for `PaymentCompletedEvent`, `PaymentFailedEvent`, and `PaymentRefundedEvent`.
   - Customer and fee metadata are resolved via `PaymentNotificationContextPort` (`UnavailablePaymentNotificationContextAdapter` fallback until the payment module adapter is wired) without modifying Mazen's event records.

## Consequences

- Rolled-back transactions produce zero audit logs and zero notifications.
- Committed payments always have an atomic audit record, and notification failures are isolated to `PENDING`/`UNDELIVERED` retry tracking.
