/* Accounts: user accounts for customers, agents, and staff.
   Scope: database foundation for Accounts module (identity/role/status only). */
CREATE TABLE dbo.user_accounts (
    user_account_id      INT IDENTITY(1,1)    NOT NULL,
    full_name            NVARCHAR(150)        NOT NULL,
    mobile_number        VARCHAR(20)          NOT NULL,
    password_hash        NVARCHAR(255)        NOT NULL,
    account_role         VARCHAR(20)          NOT NULL,
    verification_level   VARCHAR(20)          NOT NULL,
    is_blocked           BIT                  NOT NULL CONSTRAINT DF_user_accounts_is_blocked DEFAULT (0),
    blocked_reason       NVARCHAR(255)        NULL,
    blocked_at           DATETIME2(3)         NULL,
    blocked_until        DATETIME2(3)         NULL,
    created_at           DATETIME2(3)         NOT NULL CONSTRAINT DF_user_accounts_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at           DATETIME2(3)         NOT NULL CONSTRAINT DF_user_accounts_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_user_accounts PRIMARY KEY (user_account_id),
    CONSTRAINT UQ_user_accounts_mobile_number UNIQUE (mobile_number),
    CONSTRAINT CK_user_accounts_account_role CHECK (account_role IN ('CUSTOMER', 'AGENT', 'SUPPORT', 'ADMIN')),
    CONSTRAINT CK_user_accounts_verification_level CHECK (verification_level IN ('BASIC', 'VERIFIED')),
    CONSTRAINT CK_user_accounts_blocked_state CHECK (
        (is_blocked = 0 AND blocked_reason IS NULL AND blocked_at IS NULL AND blocked_until IS NULL)
        OR (is_blocked = 1 AND blocked_at IS NOT NULL)
    ),
    CONSTRAINT CK_user_accounts_blocked_until_after_blocked_at CHECK (
        blocked_until IS NULL OR blocked_at IS NULL OR blocked_until >= blocked_at
    )
);

CREATE INDEX IX_user_accounts_account_role ON dbo.user_accounts (account_role);
CREATE INDEX IX_user_accounts_is_blocked ON dbo.user_accounts (is_blocked) WHERE is_blocked = 1;
CREATE INDEX IX_user_accounts_blocked_until ON dbo.user_accounts (blocked_until) WHERE blocked_until IS NOT NULL;
