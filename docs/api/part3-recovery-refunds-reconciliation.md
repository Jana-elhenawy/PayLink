# Part 3 API and Integration Contract — Recovery, Refunds, Reconciliation

Companion to the payment lifecycle contract. All money is `DECIMAL(18, 2)` / `BigDecimal`, internal
identifiers are `Integer`, and all timestamps are UTC.

## 1. Unknown-payment recovery

- `BillerPort.checkPaymentStatus(String paymentReference)` returns `BillerStatusResponse`.
  The interface default answers `UNKNOWN`, so Part 1/2 integrations and mocks remain compatible.
- On entering `UNKNOWN`, `payments.next_retry_at` is set one minute ahead.
- `UnknownPaymentRetryScheduler` scans every 60 seconds
  (`paylink.recovery.retry-interval-ms`) for `status = UNKNOWN`,
  `reconciliation_required = 0`, and `next_retry_at <= now`.
- Backoff after each inconclusive check: attempt 1 → +5 min, attempt 2 → +15 min,
  attempt 3 → `reconciliation_required = 1`, status remains `UNKNOWN`, hold stays in place.
- `CONFIRMED` → `captureHold` + `UNKNOWN → COMPLETED` (+ agent commission when attributed).
- `REFUSED` → `UNKNOWN → FAILED` → refund flow (`releaseHold`, `FAILED → REFUNDED`).
- Transport errors and `ACCEPTED` are treated as inconclusive. `UNKNOWN` is never auto-refunded.

## 2. `POST /api/v1/payments/{id}/refund`

Request body is optional:

```json
{ "reason": "Biller definitively refused" }
```

Success (`200`):

```json
{
  "paymentId": 701,
  "paymentReference": "PAY-REF-701",
  "status": "REFUNDED",
  "refundedAmount": 122.50,
  "reason": "Biller definitively refused",
  "refundedAt": "2026-12-15T12:00:00Z"
}
```

Rules:

- Only `FAILED` may transition to `REFUNDED`; any other state returns
  `409 INVALID_STATE_TRANSITION` before any wallet call (State Pattern is the single source of
  truth).
- `WalletPort.releaseHold(paymentId)` is called at most once per payment. A persisted
  `refund_records` row (unique `payment_id`) makes repeated requests idempotent and returns the
  original record.
- Unknown payment id → `404 PAYMENT_NOT_FOUND`.

## 3. `POST /api/v1/reconciliations/run`

```json
{
  "billerCode": "ELECTROCO",
  "settlementDate": "2026-12-14",
  "items": [
    {
      "paymentReference": "PAY-REC-1",
      "amount": 100.00,
      "billerStatus": "PAID",
      "billerTransactionId": "BT-1"
    }
  ]
}
```

`settlementDate` is interpreted in UTC; PayLink payments are selected by `biller_code` and
`created_at` within `[date 00:00, date+1 00:00)`. Biller statuses `PAID`, `CONFIRMED`, and `SETTLED`
(count-insensitive) are treated as settled; other statuses are ignored for matching.

Discrepancies persisted per run:

| Type | Severity | Condition |
|---|---|---|
| `PAID_AT_BILLER_FAILED_IN_PAYLINK` | `CRITICAL` | Biller settled, PayLink `FAILED` (state is **not** changed) |
| `PAID_AT_BILLER_UNKNOWN_IN_PAYLINK` | `HIGH` | Biller settled, PayLink `UNKNOWN` (state is **not** changed) |
| `STATUS_MISMATCH` | `HIGH` | Biller settled, PayLink holds another non-`COMPLETED` state (e.g. `REFUNDED`) |
| `AMOUNT_MISMATCH` | `MEDIUM` | Settled amount matches neither `bill_amount` nor `total_amount` |
| `MISSING_IN_PAYLINK` | `HIGH` | Settled reference has no PayLink payment |
| `MISSING_IN_BILLER` | `HIGH` | PayLink `COMPLETED` payment absent from the report |

Response (`200`) returns the persisted run id, counts, status (`COMPLETED` or
`COMPLETED_WITH_DISCREPANCIES`), and every discrepancy. An invalid report returns
`400 INVALID_INPUT`.

## 4. Domain events

Published synchronously with `ApplicationEventPublisher` after the relevant transition is saved:

- `PaymentCompletedEvent(paymentId, paymentReference, billerCode, totalAmount, occurredAt)`
- `PaymentFailedEvent(paymentId, paymentReference, reasonCode, reasonMessage, occurredAt)`
- `PaymentRefundedEvent(paymentId, paymentReference, refundedAmount, reason, occurredAt)`
- `ReconciliationDiscrepancyDetectedEvent(runId, billerCode, settlementDate, paymentReference,
  type, severity, billerAmount, paylinkAmount, occurredAt)` — one event per discrepancy.

Consumers that need commit-safe handling should use `@TransactionalEventListener(phase =
AFTER_COMMIT)`.

## 5. Migration

`V10__create_recovery_reconciliation_tables.sql` adds the recovery columns/index to `payments` and
creates `refund_records`, `reconciliation_runs`, and `reconciliation_discrepancies`. V1–V3 are
unchanged. All DDL is guarded with `IF COL_LENGTH` / `IF OBJECT_ID` like V3.
