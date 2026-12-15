/* System accounts: PayLink-owned ledger accounts (fee income / clearing) needed by SRS AMB-32.
   Schema support only. No ownership or account-behavior rules are invented here.
   Forward migration: V3/V4 were already committed; this adds system-account support without rewriting them. */
CREATE TABLE dbo.system_accounts (
    system_account_id  INT IDENTITY(1,1)    NOT NULL,
    account_code       VARCHAR(50)          NOT NULL,
    account_name       NVARCHAR(100)        NOT NULL,
    account_type       VARCHAR(30)          NOT NULL,
    currency_code      CHAR(3)              NOT NULL CONSTRAINT DF_system_accounts_currency_code DEFAULT ('EGP'),
    status             VARCHAR(20)          NOT NULL CONSTRAINT DF_system_accounts_status DEFAULT ('ACTIVE'),
    created_at         DATETIME2(3)         NOT NULL CONSTRAINT DF_system_accounts_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at         DATETIME2(3)         NOT NULL CONSTRAINT DF_system_accounts_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_system_accounts PRIMARY KEY (system_account_id),
    CONSTRAINT UQ_system_accounts_account_code UNIQUE (account_code),
    CONSTRAINT CK_system_accounts_account_type CHECK (account_type IN ('FEE_INCOME', 'BILLER_CLEARING', 'PAYLINK_CLEARING', 'ADJUSTMENT')),
    CONSTRAINT CK_system_accounts_currency_code CHECK (currency_code = 'EGP'),
    CONSTRAINT CK_system_accounts_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);
