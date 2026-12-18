/* Forward migration:
   1. Add FINANCE read-only role to user_accounts check constraint (NFR-09, Section 9.3).
   2. Create wallet_top_ups persistence table for US-04 idempotency and simulated card / agent cash tracking.
   3. Seed required System Accounts idempotently for double-entry accounting (US-05, AMB-32). */

IF EXISTS (
    SELECT 1
    FROM sys.check_constraints
    WHERE name = N'CK_user_accounts_account_role'
      AND parent_object_id = OBJECT_ID(N'dbo.user_accounts')
)
BEGIN
    ALTER TABLE dbo.user_accounts
        DROP CONSTRAINT CK_user_accounts_account_role;
END;
GO

ALTER TABLE dbo.user_accounts
    ADD CONSTRAINT CK_user_accounts_account_role
        CHECK (account_role IN ('CUSTOMER', 'AGENT', 'SUPPORT', 'ADMIN', 'FINANCE'));
GO

IF OBJECT_ID(N'dbo.wallet_top_ups', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.wallet_top_ups (
        top_up_id              INT IDENTITY(1,1)    NOT NULL,
        wallet_id              INT                  NOT NULL,
        initiated_by_user_id   INT                  NOT NULL,
        method                 VARCHAR(20)          NOT NULL,
        amount                 DECIMAL(18,2)        NOT NULL,
        currency_code          CHAR(3)              NOT NULL CONSTRAINT DF_wallet_top_ups_currency_code DEFAULT ('EGP'),
        status                 VARCHAR(20)          NOT NULL,
        idempotency_key        VARCHAR(100)         NOT NULL,
        request_hash           VARCHAR(64)          NOT NULL,
        operation_id           UNIQUEIDENTIFIER     NULL,
        audit_record_id        INT                  NULL,
        failure_reason         VARCHAR(64)          NULL,
        created_at             DATETIME2(3)         NOT NULL CONSTRAINT DF_wallet_top_ups_created_at DEFAULT (SYSUTCDATETIME()),
        CONSTRAINT PK_wallet_top_ups PRIMARY KEY (top_up_id),
        CONSTRAINT FK_wallet_top_ups_wallet FOREIGN KEY (wallet_id) REFERENCES dbo.wallets (wallet_id),
        CONSTRAINT FK_wallet_top_ups_initiator FOREIGN KEY (initiated_by_user_id) REFERENCES dbo.user_accounts (user_account_id),
        CONSTRAINT UQ_wallet_top_ups_actor_idempotency UNIQUE (initiated_by_user_id, idempotency_key),
        CONSTRAINT CK_wallet_top_ups_method CHECK (method IN ('CARD', 'AGENT_CASH')),
        CONSTRAINT CK_wallet_top_ups_amount_positive CHECK (amount > 0),
        CONSTRAINT CK_wallet_top_ups_currency_code CHECK (currency_code = 'EGP'),
        CONSTRAINT CK_wallet_top_ups_status CHECK (status IN ('APPROVED', 'DECLINED')),
        CONSTRAINT CK_wallet_top_ups_operation_consistency CHECK (
            (status = 'APPROVED' AND operation_id IS NOT NULL)
            OR (status = 'DECLINED' AND operation_id IS NULL)
        )
    );

    CREATE INDEX IX_wallet_top_ups_wallet_created_at
        ON dbo.wallet_top_ups (wallet_id, created_at DESC);
END;
GO

INSERT INTO dbo.system_accounts (account_code, account_name, account_type, currency_code, status)
SELECT v.account_code, v.account_name, v.account_type, 'EGP', 'ACTIVE'
FROM (
    VALUES
        ('PAYLINK_CLEARING',      N'PayLink Clearing Account',      'PAYLINK_CLEARING'),
        ('PAYLINK_HOLD_CLEARING', N'PayLink Hold Clearing Account', 'PAYLINK_CLEARING'),
        ('FEE_INCOME',            N'PayLink Fee Income Account',    'FEE_INCOME'),
        ('BILLER_CLEARING',       N'PayLink Biller Clearing',       'BILLER_CLEARING')
) AS v (account_code, account_name, account_type)
WHERE NOT EXISTS (
    SELECT 1
    FROM dbo.system_accounts s
    WHERE s.account_code = v.account_code
);
GO
