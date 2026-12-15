/* Audit logs: append-only record of money movements and administrative actions (US-25, AC-25.3).
   INSTEAD OF UPDATE, DELETE trigger enforces immutability at the database level. */
CREATE TABLE dbo.audit_logs (
    audit_log_id            INT IDENTITY(1,1)    NOT NULL,
    actor_type              VARCHAR(20)          NOT NULL,
    actor_id                INT                  NULL,
    actor_name              NVARCHAR(150)        NOT NULL,
    action                  VARCHAR(80)          NOT NULL,
    entity_type             VARCHAR(80)          NOT NULL,
    entity_id               VARCHAR(100)         NOT NULL,
    reason                  NVARCHAR(500)        NOT NULL,
    before_value            NVARCHAR(MAX)        NULL,
    after_value             NVARCHAR(MAX)        NULL,
    financial_operation_id  UNIQUEIDENTIFIER     NULL,
    occurred_at             DATETIME2(3)         NOT NULL CONSTRAINT DF_audit_logs_occurred_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_audit_logs PRIMARY KEY (audit_log_id),
    CONSTRAINT CK_audit_logs_actor_type CHECK (actor_type IN ('USER', 'SYSTEM')),
    CONSTRAINT CK_audit_logs_actor_consistency CHECK (
        (actor_type = 'USER' AND actor_id IS NOT NULL)
        OR (actor_type = 'SYSTEM')
    )
);

CREATE INDEX IX_audit_logs_occurred_at ON dbo.audit_logs (occurred_at DESC);
CREATE INDEX IX_audit_logs_entity ON dbo.audit_logs (entity_type, entity_id, occurred_at DESC);
CREATE INDEX IX_audit_logs_action ON dbo.audit_logs (action, occurred_at DESC);
CREATE INDEX IX_audit_logs_financial_operation_id
    ON dbo.audit_logs (financial_operation_id)
    WHERE financial_operation_id IS NOT NULL;
GO

/* AC-25.3: audit records cannot be updated or deleted once written. */
CREATE TRIGGER dbo.TR_audit_logs_immutable
ON dbo.audit_logs
INSTEAD OF UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 50002, 'Audit logs are immutable: updates and deletes are not allowed (AC-25.3).', 1;
END;
GO
