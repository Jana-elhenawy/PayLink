# ADR-001: Database-Backed Notification Retry Scheduler & Channel Strategy

- **Status:** Accepted
- **Stories:** US-22, US-23, HC-5

## Context

PayLink sends both SMS and push notifications when a payment reaches a terminal state (`PAYMENT_COMPLETED`, `PAYMENT_FAILED`, `PAYMENT_REFUNDED`). External notification providers can fail transiently or experience full outages (HC-5), and retries must survive application restarts (AC-23.5) with configurable retry count and interval (AC-23.6). Each channel (`SMS`, `PUSH`) must track its own status and retry count independently (AC-23.4).

## Decision

1. **Persistent state in SQL Server (`V41__create_notifications.sql`, `V42__create_notification_attempts.sql`):**
   - `NotificationService` (`com.paylink.notification.service.NotificationService`) creates one `Notification` row per `NotificationChannel` (`SMS`, `PUSH`), each with its own `status` (`PENDING`, `DELIVERED`, `UNDELIVERED`), `attempts`, and `next_attempt_at`.
   - Every delivery attempt is persisted in `NotificationAttempt` (`SUCCESS` or `FAILED`, timestamp, error message).
   - `NotificationRetryScheduler` (`com.paylink.notification.service.NotificationRetryScheduler`) polls `PENDING` rows whose `next_attempt_at <= now` using `@Scheduled` and `NotificationProperties` (`paylink.notifications.max-retries=3`, `paylink.notifications.retry-interval=PT1M`). After 4 failed attempts (1 initial + 3 retries), status transitions to `UNDELIVERED`.
2. **Strategy Pattern for channel delivery:**
   - `NotificationChannelStrategy` (`com.paylink.notification.port.NotificationChannelStrategy`) defines `channel()` and `deliver(Notification)`.
   - `SmsNotificationStrategy` delegates to `SmsProvider` (stubbed by `StubSmsProvider` with `failAlways` toggle), and `PushNotificationStrategy` delegates to `PushProvider` (stubbed by `StubPushProvider`).
3. **Concurrent duplicate isolation:**
   - A unique constraint `UQ_notifications_payment_channel_template` prevents duplicate notifications per `(payment_reference, channel, template_code)`. `NotificationService.sendForChannel(...)` catches `DataIntegrityViolationException` and provider exceptions per channel so neither duplicates nor outages on one channel affect the other channel.

## Consequences

- Scheduled retries survive process restarts without an external message broker.
- Adding a new channel (e.g., email) only requires a new `NotificationChannel` value and a `NotificationChannelStrategy` implementation.
