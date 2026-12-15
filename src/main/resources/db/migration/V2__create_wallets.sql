/* Wallets: one wallet per account (customer/agent/etc.).
   Balances are ledger-derived in domain logic; no stored balance columns. */
CREATE TABLE dbo.wallets (
    wallet_id        INT IDENTITY(1,1)    NOT NULL,
    user_account_id  INT                  NOT NULL,
    wallet_kind      VARCHAR(20)          NOT NULL CONSTRAINT DF_wallets_wallet_kind DEFAULT ('CUSTOMER'),
    currency_code    CHAR(3)              NOT NULL CONSTRAINT DF_wallets_currency_code DEFAULT ('EGP'),
    status           VARCHAR(20)          NOT NULL CONSTRAINT DF_wallets_status DEFAULT ('ACTIVE'),
    created_at       DATETIME2(3)         NOT NULL CONSTRAINT DF_wallets_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at       DATETIME2(3)         NOT NULL CONSTRAINT DF_wallets_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_wallets PRIMARY KEY (wallet_id),
    CONSTRAINT UQ_wallets_user_account_id UNIQUE (user_account_id),
    CONSTRAINT FK_wallets_user_account FOREIGN KEY (user_account_id) REFERENCES dbo.user_accounts (user_account_id),
    CONSTRAINT CK_wallets_wallet_kind CHECK (wallet_kind IN ('CUSTOMER', 'AGENT')),
    CONSTRAINT CK_wallets_currency_code CHECK (currency_code = 'EGP'),
    CONSTRAINT CK_wallets_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'CLOSED'))
);

CREATE INDEX IX_wallets_status ON dbo.wallets (status);
