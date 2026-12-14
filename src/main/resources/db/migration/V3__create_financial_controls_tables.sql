-- PayLink Part 2: Financial Controls Schema (Microsoft SQL Server / T-SQL)
-- Companion to V1__create_payment_core_tables.sql.
-- V2 is owned by the Biller Catalog module, so this financial-controls migration is V3.
-- Money uses DECIMAL(18, 2); internal IDs use INT IDENTITY(1, 1).

-- ---------------------------------------------------------------------------
-- Agent attribution on payments
-- ---------------------------------------------------------------------------
IF COL_LENGTH(N'dbo.payments', N'agent_id') IS NULL
BEGIN
    ALTER TABLE dbo.payments ADD agent_id INT NULL;
END;
GO

IF COL_LENGTH(N'dbo.payments', N'agent_wallet_id') IS NULL
BEGIN
    ALTER TABLE dbo.payments ADD agent_wallet_id INT NULL;
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE name = N'ix_payments_agent_id' AND object_id = OBJECT_ID(N'dbo.payments')
)
BEGIN
    CREATE INDEX ix_payments_agent_id ON dbo.payments (agent_id);
END;
GO

-- ---------------------------------------------------------------------------
-- Promotions: an active window overrides the service fee to 0.00 EGP.
-- ---------------------------------------------------------------------------
IF OBJECT_ID(N'dbo.promotions', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.promotions (
        id             INT IDENTITY(1,1) NOT NULL,
        biller_code    VARCHAR(50)       NOT NULL,
        promotion_name NVARCHAR(100)     NOT NULL,
        start_time     DATETIME2         NOT NULL,
        end_time       DATETIME2         NOT NULL,
        active         BIT               NOT NULL CONSTRAINT DF_promotions_active DEFAULT 1,
        created_at     DATETIME2         NOT NULL CONSTRAINT DF_promotions_created_at DEFAULT SYSUTCDATETIME(),
        updated_at     DATETIME2         NOT NULL CONSTRAINT DF_promotions_updated_at DEFAULT SYSUTCDATETIME(),
        CONSTRAINT pk_promotions PRIMARY KEY (id),
        CONSTRAINT ck_promotions_window CHECK (end_time > start_time)
    );

    CREATE INDEX ix_promotions_biller_window
        ON dbo.promotions (biller_code, active, start_time, end_time);
END;
GO

-- ---------------------------------------------------------------------------
-- Agent commissions: one commission per completed agent payment.
-- ---------------------------------------------------------------------------
IF OBJECT_ID(N'dbo.agent_commissions', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.agent_commissions (
        id                 INT IDENTITY(1,1) NOT NULL,
        payment_id         INT               NOT NULL,
        agent_id           INT               NOT NULL,
        agent_wallet_id    INT               NULL,
        service_fee_amount DECIMAL(18, 2)    NOT NULL,
        commission_amount  DECIMAL(18, 2)    NOT NULL,
        created_at         DATETIME2         NOT NULL CONSTRAINT DF_agent_commissions_created_at DEFAULT SYSUTCDATETIME(),
        CONSTRAINT pk_agent_commissions PRIMARY KEY (id),
        CONSTRAINT uk_agent_commissions_payment UNIQUE (payment_id),
        CONSTRAINT fk_agent_commissions_payment
            FOREIGN KEY (payment_id) REFERENCES dbo.payments (id),
        CONSTRAINT ck_agent_commissions_service_fee CHECK (service_fee_amount >= 0),
        CONSTRAINT ck_agent_commissions_amount CHECK (commission_amount >= 0)
    );

    CREATE INDEX ix_agent_commissions_agent_id
        ON dbo.agent_commissions (agent_id, created_at DESC);
END;
GO

-- ---------------------------------------------------------------------------
-- Daily usage: per-user bill-payment totals used by daily limit checks.
-- ---------------------------------------------------------------------------
IF OBJECT_ID(N'dbo.daily_usage', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.daily_usage (
        id                 INT IDENTITY(1,1) NOT NULL,
        user_id            INT               NOT NULL,
        usage_date         DATE              NOT NULL,
        total_bill_amount  DECIMAL(18, 2)    NOT NULL CONSTRAINT DF_daily_usage_total DEFAULT 0.00,
        payment_count      INT               NOT NULL CONSTRAINT DF_daily_usage_count DEFAULT 0,
        created_at         DATETIME2         NOT NULL CONSTRAINT DF_daily_usage_created_at DEFAULT SYSUTCDATETIME(),
        updated_at         DATETIME2         NOT NULL CONSTRAINT DF_daily_usage_updated_at DEFAULT SYSUTCDATETIME(),
        version            BIGINT            NOT NULL CONSTRAINT DF_daily_usage_version DEFAULT 0,
        CONSTRAINT pk_daily_usage PRIMARY KEY (id),
        CONSTRAINT uk_daily_usage_user_date UNIQUE (user_id, usage_date),
        CONSTRAINT ck_daily_usage_total CHECK (total_bill_amount >= 0),
        CONSTRAINT ck_daily_usage_count CHECK (payment_count >= 0)
    );

    CREATE INDEX ix_daily_usage_user_date ON dbo.daily_usage (user_id, usage_date);
END;
GO

-- ---------------------------------------------------------------------------
-- Temporary velocity blocks created by the fraud chain.
-- ---------------------------------------------------------------------------
IF OBJECT_ID(N'dbo.velocity_blocks', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.velocity_blocks (
        id            INT IDENTITY(1,1) NOT NULL,
        user_id       INT               NOT NULL,
        blocked_until DATETIME2         NOT NULL,
        reason_code   VARCHAR(64)       NOT NULL,
        created_at    DATETIME2         NOT NULL CONSTRAINT DF_velocity_blocks_created_at DEFAULT SYSUTCDATETIME(),
        CONSTRAINT pk_velocity_blocks PRIMARY KEY (id)
    );

    CREATE INDEX ix_velocity_blocks_user_until
        ON dbo.velocity_blocks (user_id, blocked_until DESC);
END;
GO
