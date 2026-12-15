/* Ledger entries: append-only money movements for wallet accounts.
   Scope-limited foundation: wallet-owned entries only (system/PayLink accounts can be added by later migration).
   payment_id is nullable and has no FK because Payments table is outside this assigned scope. */
CREATE TABLE dbo.ledger_entries (
    ledger_entry_id     INT IDENTITY(1,1)    NOT NULL,
    wallet_id           INT                  NOT NULL,
    payment_id          INT                  NULL,
    operation_id        UNIQUEIDENTIFIER     NOT NULL,
    audit_record_id     INT                  NULL,
    entry_type          VARCHAR(40)          NOT NULL,
    direction           VARCHAR(10)          NOT NULL,
    amount              DECIMAL(18,2)        NOT NULL,
    currency_code       CHAR(3)              NOT NULL CONSTRAINT DF_ledger_entries_currency_code DEFAULT ('EGP'),
    payment_reference   VARCHAR(64)          NULL,
    reference_type      VARCHAR(40)          NULL,
    reference_id        VARCHAR(64)          NULL,
    note                NVARCHAR(255)        NULL,
    created_at          DATETIME2(3)         NOT NULL CONSTRAINT DF_ledger_entries_created_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_ledger_entries PRIMARY KEY (ledger_entry_id),
    CONSTRAINT FK_ledger_entries_wallet FOREIGN KEY (wallet_id) REFERENCES dbo.wallets (wallet_id),
    CONSTRAINT CK_ledger_entries_direction CHECK (direction IN ('DEBIT', 'CREDIT')),
    CONSTRAINT CK_ledger_entries_amount_positive CHECK (amount > 0),
    CONSTRAINT CK_ledger_entries_currency_code CHECK (currency_code = 'EGP'),
    CONSTRAINT CK_ledger_entries_entry_type CHECK (entry_type IN (
        'TOP_UP',
        'HOLD',
        'HOLD_RELEASE',
        'PAYMENT_CAPTURE',
        'FEE_INCOME',
        'AGENT_COMMISSION',
        'REFUND',
        'ADJUSTMENT'
    ))
);

CREATE INDEX IX_ledger_entries_wallet_created_at ON dbo.ledger_entries (wallet_id, created_at DESC);
CREATE INDEX IX_ledger_entries_operation_id ON dbo.ledger_entries (operation_id);
CREATE INDEX IX_ledger_entries_payment_id ON dbo.ledger_entries (payment_id) WHERE payment_id IS NOT NULL;
CREATE INDEX IX_ledger_entries_payment_reference ON dbo.ledger_entries (payment_reference) WHERE payment_reference IS NOT NULL;
CREATE INDEX IX_ledger_entries_reference ON dbo.ledger_entries (reference_type, reference_id) WHERE reference_type IS NOT NULL AND reference_id IS NOT NULL;
GO

/* AC-05.3: posted ledger entries cannot be updated or deleted. Inserts remain allowed. */
CREATE TRIGGER dbo.TR_ledger_entries_immutable
ON dbo.ledger_entries
AFTER UPDATE, DELETE
AS
BEGIN
    SET NOCOUNT ON;
    THROW 50001, 'Ledger entries are immutable: updates and deletes are not allowed (AC-05.3).', 1;
END;
GO
