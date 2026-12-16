/* Notifications: one record per channel (SMS, PUSH) for payment lifecycle outcomes (US-22, US-23).
   Supports DB-backed scheduled retries that survive application restarts (AC-23.5). */
CREATE TABLE dbo.notifications (
    notification_id    INT IDENTITY(1,1)    NOT NULL,
    payment_reference  VARCHAR(64)          NOT NULL,
    user_id            INT                  NOT NULL,
    channel            VARCHAR(20)          NOT NULL,
    template_code      VARCHAR(50)          NOT NULL,
    body               NVARCHAR(1000)       NOT NULL,
    status             VARCHAR(20)          NOT NULL CONSTRAINT DF_notifications_status DEFAULT ('PENDING'),
    attempts           INT                  NOT NULL CONSTRAINT DF_notifications_attempts DEFAULT (0),
    next_attempt_at    DATETIME2(3)         NULL,
    last_error         NVARCHAR(500)        NULL,
    created_at         DATETIME2(3)         NOT NULL CONSTRAINT DF_notifications_created_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_notifications PRIMARY KEY (notification_id),
    CONSTRAINT CK_notifications_channel CHECK (channel IN ('SMS', 'PUSH')),
    CONSTRAINT CK_notifications_status CHECK (status IN ('PENDING', 'DELIVERED', 'UNDELIVERED')),
    CONSTRAINT CK_notifications_attempts_non_negative CHECK (attempts >= 0),
    CONSTRAINT UQ_notifications_payment_channel_template UNIQUE (payment_reference, channel, template_code)
);

CREATE INDEX IX_notifications_payment_reference
    ON dbo.notifications (payment_reference);
CREATE INDEX IX_notifications_pending_next_attempt
    ON dbo.notifications (status, next_attempt_at)
    WHERE status = 'PENDING';
GO
