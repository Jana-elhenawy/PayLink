/* Wallet holds: reserves funds for in-flight payment operations.
   Scope foundation only; no FK to payments table (outside assigned scope).
   Status models hold lifecycle minimally: HELD -> RELEASED/CAPTURED. */
CREATE TABLE dbo.wallet_holds (
    wallet_hold_id         INT IDENTITY(1,1)    NOT NULL,
    wallet_id              INT                  NOT NULL,
    payment_id             INT                  NULL,
    payment_reference      VARCHAR(64)          NULL,
    hold_operation_id      UNIQUEIDENTIFIER     NOT NULL,
    release_operation_id   UNIQUEIDENTIFIER     NULL,
    capture_operation_id   UNIQUEIDENTIFIER     NULL,
    amount                 DECIMAL(18,2)        NOT NULL,
    currency_code          CHAR(3)              NOT NULL CONSTRAINT DF_wallet_holds_currency_code DEFAULT ('EGP'),
    status                 VARCHAR(20)          NOT NULL,
    held_at                DATETIME2(3)         NOT NULL CONSTRAINT DF_wallet_holds_held_at DEFAULT (SYSUTCDATETIME()),
    released_at            DATETIME2(3)         NULL,
    captured_at            DATETIME2(3)         NULL,
    updated_at             DATETIME2(3)         NOT NULL CONSTRAINT DF_wallet_holds_updated_at DEFAULT (SYSUTCDATETIME()),
    note                   NVARCHAR(255)        NULL,
    CONSTRAINT PK_wallet_holds PRIMARY KEY (wallet_hold_id),
    CONSTRAINT FK_wallet_holds_wallet FOREIGN KEY (wallet_id) REFERENCES dbo.wallets (wallet_id),
    CONSTRAINT CK_wallet_holds_amount_positive CHECK (amount > 0),
    CONSTRAINT CK_wallet_holds_currency_code CHECK (currency_code = 'EGP'),
    CONSTRAINT CK_wallet_holds_status CHECK (status IN ('HELD', 'RELEASED', 'CAPTURED')),
    CONSTRAINT CK_wallet_holds_payment_identifier CHECK (payment_id IS NOT NULL OR payment_reference IS NOT NULL),
    CONSTRAINT CK_wallet_holds_status_timestamps CHECK (
        (status = 'HELD' AND released_at IS NULL AND captured_at IS NULL AND release_operation_id IS NULL AND capture_operation_id IS NULL)
        OR (status = 'RELEASED' AND released_at IS NOT NULL AND release_operation_id IS NOT NULL AND captured_at IS NULL AND capture_operation_id IS NULL)
        OR (status = 'CAPTURED' AND captured_at IS NOT NULL AND capture_operation_id IS NOT NULL AND released_at IS NULL AND release_operation_id IS NULL)
    )
);

CREATE INDEX IX_wallet_holds_wallet_status_held_at ON dbo.wallet_holds (wallet_id, status, held_at DESC);
CREATE INDEX IX_wallet_holds_payment_id ON dbo.wallet_holds (payment_id) WHERE payment_id IS NOT NULL;
CREATE UNIQUE INDEX UX_wallet_holds_payment_id_held
    ON dbo.wallet_holds (payment_id)
    WHERE payment_id IS NOT NULL AND status = 'HELD';
CREATE UNIQUE INDEX UX_wallet_holds_payment_reference_held
    ON dbo.wallet_holds (payment_reference)
    WHERE payment_reference IS NOT NULL AND status = 'HELD';
CREATE UNIQUE INDEX UX_wallet_holds_hold_operation_id ON dbo.wallet_holds (hold_operation_id);
CREATE UNIQUE INDEX UX_wallet_holds_release_operation_id
    ON dbo.wallet_holds (release_operation_id)
    WHERE release_operation_id IS NOT NULL;
CREATE UNIQUE INDEX UX_wallet_holds_capture_operation_id
    ON dbo.wallet_holds (capture_operation_id)
    WHERE capture_operation_id IS NOT NULL;
