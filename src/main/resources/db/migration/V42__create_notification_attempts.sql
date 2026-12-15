/* Notification attempts: tracks each delivery attempt with timestamp and result (AC-23.1). */
CREATE TABLE dbo.notification_attempts (
    notification_attempt_id  INT IDENTITY(1,1)    NOT NULL,
    notification_id          INT                  NOT NULL,
    attempt_number           INT                  NOT NULL,
    attempted_at             DATETIME2(3)         NOT NULL CONSTRAINT DF_notification_attempts_attempted_at DEFAULT (SYSUTCDATETIME()),
    result                   VARCHAR(20)          NOT NULL,
    error_message            NVARCHAR(500)        NULL,
    CONSTRAINT PK_notification_attempts PRIMARY KEY (notification_attempt_id),
    CONSTRAINT FK_notification_attempts_notification
        FOREIGN KEY (notification_id) REFERENCES dbo.notifications (notification_id),
    CONSTRAINT CK_notification_attempts_number_positive CHECK (attempt_number >= 1),
    CONSTRAINT CK_notification_attempts_result CHECK (result IN ('SUCCESS', 'FAILED'))
);

CREATE INDEX IX_notification_attempts_notification_id
    ON dbo.notification_attempts (notification_id, attempt_number);
GO
