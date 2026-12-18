-- PayLink Part 3: Recovery, Refund Orchestration, and Reconciliation Schema
-- Companion to the payment core, biller catalog, and financial controls migrations.
-- Money uses DECIMAL(18, 2); internal IDs use INT IDENTITY(1, 1); timestamps are UTC DATETIME2.

-- ---------------------------------------------------------------------------
-- Unknown-payment recovery tracking on payments
-- ---------------------------------------------------------------------------
IF COL_LENGTH(N'dbo.payments', N'retry_count') IS NULL
BEGIN
    ALTER TABLE dbo.payments
        ADD retry_count INT NOT NULL
            CONSTRAINT DF_payments_retry_count DEFAULT 0;
END;
GO

IF COL_LENGTH(N'dbo.payments', N'last_retry_at') IS NULL
BEGIN
    ALTER TABLE dbo.payments ADD last_retry_at DATETIME2 NULL;
END;
GO

IF COL_LENGTH(N'dbo.payments', N'next_retry_at') IS NULL
BEGIN
    ALTER TABLE dbo.payments ADD next_retry_at DATETIME2 NULL;
END;
GO

IF COL_LENGTH(N'dbo.payments', N'reconciliation_required') IS NULL
BEGIN
    ALTER TABLE dbo.payments
        ADD reconciliation_required BIT NOT NULL
            CONSTRAINT DF_payments_reconciliation_required DEFAULT 0;
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE name = N'ix_payments_recovery_due' AND object_id = OBJECT_ID(N'dbo.payments')
)
BEGIN
    CREATE INDEX ix_payments_recovery_due
        ON dbo.payments (status, reconciliation_required, next_retry_at);
END;
GO

-- ---------------------------------------------------------------------------
-- Refund records: one durable refund per payment (idempotent hold release)
-- ---------------------------------------------------------------------------
IF OBJECT_ID(N'dbo.refund_records', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.refund_records (
        id                INT IDENTITY(1,1) NOT NULL,
        payment_id        INT               NOT NULL,
        payment_reference VARCHAR(64)       NOT NULL,
        amount            DECIMAL(18, 2)    NOT NULL,
        reason            VARCHAR(255)      NOT NULL,
        status            VARCHAR(30)       NOT NULL,
        refunded_at       DATETIME2         NOT NULL,
        created_at        DATETIME2         NOT NULL
            CONSTRAINT DF_refund_records_created_at DEFAULT SYSUTCDATETIME(),
        CONSTRAINT pk_refund_records PRIMARY KEY (id),
        CONSTRAINT uk_refund_records_payment UNIQUE (payment_id),
        CONSTRAINT fk_refund_records_payment
            FOREIGN KEY (payment_id) REFERENCES dbo.payments (id),
        CONSTRAINT ck_refund_records_amount CHECK (amount >= 0)
    );

    CREATE INDEX ix_refund_records_reference
        ON dbo.refund_records (payment_reference);
END;
GO

-- ---------------------------------------------------------------------------
-- Nightly reconciliation runs
-- ---------------------------------------------------------------------------
IF OBJECT_ID(N'dbo.reconciliation_runs', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.reconciliation_runs (
        id                         INT IDENTITY(1,1) NOT NULL,
        biller_code                VARCHAR(50)       NOT NULL,
        settlement_date            DATE              NOT NULL,
        status                     VARCHAR(40)       NOT NULL,
        started_at                 DATETIME2         NOT NULL,
        completed_at               DATETIME2         NULL,
        biller_item_count          INT               NOT NULL
            CONSTRAINT DF_reconciliation_runs_biller_items DEFAULT 0,
        paylink_payment_count      INT               NOT NULL
            CONSTRAINT DF_reconciliation_runs_paylink_payments DEFAULT 0,
        matched_count              INT               NOT NULL
            CONSTRAINT DF_reconciliation_runs_matched DEFAULT 0,
        discrepancy_count          INT               NOT NULL
            CONSTRAINT DF_reconciliation_runs_discrepancies DEFAULT 0,
        critical_discrepancy_count INT               NOT NULL
            CONSTRAINT DF_reconciliation_runs_critical DEFAULT 0,
        CONSTRAINT pk_reconciliation_runs PRIMARY KEY (id),
        CONSTRAINT ck_reconciliation_runs_counts CHECK (
            biller_item_count >= 0
            AND paylink_payment_count >= 0
            AND matched_count >= 0
            AND discrepancy_count >= 0
            AND critical_discrepancy_count >= 0
        )
    );

    CREATE INDEX ix_reconciliation_runs_biller_date
        ON dbo.reconciliation_runs (biller_code, settlement_date DESC);
END;
GO

-- ---------------------------------------------------------------------------
-- Reconciliation discrepancies: one row per mismatch, never mutates payments
-- ---------------------------------------------------------------------------
IF OBJECT_ID(N'dbo.reconciliation_discrepancies', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.reconciliation_discrepancies (
        id                    INT IDENTITY(1,1) NOT NULL,
        run_id                INT               NOT NULL,
        payment_id            INT               NULL,
        payment_reference     VARCHAR(64)       NULL,
        biller_transaction_id VARCHAR(100)      NULL,
        discrepancy_type      VARCHAR(50)       NOT NULL,
        severity              VARCHAR(20)       NOT NULL,
        biller_status         VARCHAR(30)       NULL,
        paylink_status        VARCHAR(30)       NULL,
        biller_amount         DECIMAL(18, 2)    NULL,
        paylink_amount        DECIMAL(18, 2)    NULL,
        details               VARCHAR(500)      NULL,
        resolved              BIT               NOT NULL
            CONSTRAINT DF_reconciliation_discrepancies_resolved DEFAULT 0,
        detected_at           DATETIME2         NOT NULL,
        CONSTRAINT pk_reconciliation_discrepancies PRIMARY KEY (id),
        CONSTRAINT fk_reconciliation_discrepancies_run
            FOREIGN KEY (run_id) REFERENCES dbo.reconciliation_runs (id) ON DELETE CASCADE,
        CONSTRAINT fk_reconciliation_discrepancies_payment
            FOREIGN KEY (payment_id) REFERENCES dbo.payments (id)
    );

    CREATE INDEX ix_reconciliation_discrepancies_run
        ON dbo.reconciliation_discrepancies (run_id, severity);

    CREATE INDEX ix_reconciliation_discrepancies_reference
        ON dbo.reconciliation_discrepancies (payment_reference);
END;
GO
