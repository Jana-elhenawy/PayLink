# Audit, Notification, Support & Administration API Contract

## Authentication & Role Guard

All endpoints below are protected by `RoleAuthorizationInterceptor` (`com.paylink.common.security.RoleAuthorizationInterceptor`) and `@RequireRole` (`com.paylink.common.security.RequireRole`) without Spring Security.

- **Header**: `X-Caller-Id: <positive-integer-user-id>`
- **Server-side role resolution**: `HeaderCurrentUserProvider` reads only `X-Caller-Id`, loads `UserAccount` from `dbo.user_accounts` via `CallerAccountRepository`, and uses `UserAccount.getAccountRole()` (`com.paylink.domain.account.AccountRole`). Client-supplied role headers are never read or trusted.
- **Auth errors**:
  - `401 Unauthorized` (`AUTHENTICATION_REQUIRED`): missing, blank, non-numeric, non-positive, or unknown `X-Caller-Id`.
  - `403 Forbidden` (`ACCESS_DENIED`): authenticated caller lacks the required `AccountRole`. Every denial is logged with `userId`, `role`, `method`, `path`, and `ACCESS_DENIED` (NFR-09.8), without logging credentials.

---

## 1. Audit Log API (`com.paylink.audit`)

### `GET /api/audit`
- **Allowed roles**: `ADMIN` *(SRS Section 9.3 also specifies `FINANCE` read-only; pending team approval to add `FINANCE` to `AccountRole` and `dbo.user_accounts`)*.
- **Query parameters** (all optional):
  - `entityType` (string)
  - `entityId` (string)
  - `action` (string)
  - `from` (ISO-8601 UTC `Instant`)
  - `to` (ISO-8601 UTC `Instant`)
  - `page`, `size`, `sort` (defaults: `size=20`, `sort=occurredAt,DESC`)
- **Response (`200 OK`)**: `Page<AuditLogResponse>`:
  ```json
  {
    "content": [
      {
        "id": 1,
        "actorType": "USER",
        "actorId": 30,
        "actorName": "support#30",
        "action": "ACCOUNT_BLOCKED",
        "entityType": "USER_ACCOUNT",
        "entityId": "42",
        "reason": "Suspicious rapid payments",
        "beforeValue": "blocked=false",
        "afterValue": "blocked=true",
        "financialOperationId": null,
        "occurredAt": "2026-12-15T12:00:00Z"
      }
    ]
  }
  ```
- **Immutability**: No `POST`, `PUT`, `PATCH`, or `DELETE` endpoints exist (`405 Method Not Allowed`). Persistence uses an append-only `AuditLogRepository` and SQL Server `INSTEAD OF UPDATE, DELETE` trigger `TR_audit_logs_immutable`.

---

## 2. Support Notification Status API (`com.paylink.notification`)

### `GET /api/support/notifications?paymentReference={reference}`
- **Allowed roles**: `SUPPORT`
- **Query parameters**:
  - `paymentReference` (required, non-blank)
- **Response (`200 OK`)**: `List<NotificationResponse>` (one entry per channel `SMS`, `PUSH`, with `attemptHistory`):
  ```json
  [
    {
      "id": 1,
      "paymentReference": "PAY-500",
      "userId": 5,
      "channel": "SMS",
      "templateCode": "PAYMENT_COMPLETED",
      "status": "UNDELIVERED",
      "attempts": 4,
      "nextAttemptAt": null,
      "lastError": "SMS provider unavailable (simulated HC-5 outage)",
      "createdAt": "2026-12-15T12:00:00Z",
      "attemptHistory": [
        {
          "id": 1,
          "attemptNumber": 1,
          "attemptedAt": "2026-12-15T12:00:00Z",
          "result": "FAILED",
          "errorMessage": "SMS provider unavailable (simulated HC-5 outage)"
        }
      ]
    }
  ]
  ```
- **Errors**:
  - `400 Bad Request` (`INVALID_NOTIFICATION_REQUEST`): blank `paymentReference`.

---

## 3. Support Payment Search & History API (`com.paylink.support`)

### `GET /api/support/payments/{reference}`
- **Allowed roles**: `SUPPORT`
- **Response (`200 OK`)**: `SupportPaymentHistoryResponse` containing customer, biller, `amount`, `fee`, `total`, `state`, `rejectionReason` (populated for `REJECTED` payments), `agentId`, `terminalId`, timestamps, chronologically ordered `stateTransitions`, linked `ledgerEntries` (from `SupportLedgerRepository`), `billerResponses`, `callbacks`, `retryAttempts`, and `notifications`.
- **Errors**:
  - `404 Not Found` (`PAYMENT_NOT_FOUND`): payment reference does not exist.
- **Integration ports**: `SupportPaymentLookupPort` and `SupportBillerHistoryPort` return empty/not-found fallbacks until the payment and biller modules are merged.

### `GET /api/support/payments`
- **Allowed roles**: `SUPPORT`
- **Query parameters** (all optional): `status`, `userId`, `from` (ISO-8601), `to` (ISO-8601), plus `Pageable` (`size=20`, `sort=createdAt,DESC`).
- **Response (`200 OK`)**: `Page<SupportPaymentSummaryDto>`.

---

## 4. Support Account Block & Unblock API (`com.paylink.admin`)

### `POST /api/admin/accounts/{userId}/block`
- **Allowed roles**: `SUPPORT`
- **Request body**:
  ```json
  { "reason": "Suspicious rapid payments" }
  ```
- **Response (`200 OK`)**: `AccountBlockResponse` (`userId`, `blocked`, `changed`, `reason`, `blockedAt`, `message`).
  - If the account is already blocked, no DB update or duplicate audit record is written (`changed: false`).
  - In-progress payments are not modified.

### `POST /api/admin/accounts/{userId}/unblock`
- **Allowed roles**: `SUPPORT`
- **Request body**:
  ```json
  { "reason": "Verified customer identity" }
  ```
- **Response (`200 OK`)**: `AccountBlockResponse` (`blocked: false`, `changed`, `reason`, `blockedAt: null`, `message`).
  - Clears `is_blocked`, `blocked_reason`, `blocked_at`, and `blocked_until` on `dbo.user_accounts`, clears any active velocity block via `VelocityBlockClearPort`, and records `ACCOUNT_UNBLOCKED` in the audit log within the same transaction.
- **Errors**:
  - `400 Bad Request` (`INVALID_INPUT`): missing or blank `reason`, or non-positive `userId`.
  - `404 Not Found` (`ACCOUNT_NOT_FOUND`): `userId` does not exist in `dbo.user_accounts`.
