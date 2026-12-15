-- Biller Catalog and External Integration tables.
-- Companion to V7__create_payment_core_tables.sql; owned by Youssef (Amgad).
-- SQL Server 2022 compatible: exact DECIMAL, NVARCHAR for human text,
-- VARCHAR for ASCII codes/references, DATETIME2 for timestamps.

IF OBJECT_ID(N'dbo.biller', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.biller (
        biller_id        UNIQUEIDENTIFIER NOT NULL PRIMARY KEY,
        biller_code      VARCHAR(50)      NOT NULL UNIQUE,
        biller_name      NVARCHAR(100)    NOT NULL,
        biller_type      VARCHAR(50)      NOT NULL,
        provider_code    VARCHAR(50)      NOT NULL,
        active           BIT              NOT NULL CONSTRAINT DF_BILLER_active DEFAULT 1,
        created_at       DATETIME2(0)     NOT NULL CONSTRAINT DF_BILLER_created_at DEFAULT SYSUTCDATETIME(),
        updated_at       DATETIME2(0)     NOT NULL CONSTRAINT DF_BILLER_updated_at DEFAULT SYSUTCDATETIME(),
        CONSTRAINT CK_BILLER_code CHECK (biller_code <> N''),
        CONSTRAINT CK_BILLER_provider CHECK (provider_code <> N'')
    );
END;
GO

IF OBJECT_ID(N'dbo.service', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.service (
        service_id        UNIQUEIDENTIFIER NOT NULL PRIMARY KEY,
        biller_id         UNIQUEIDENTIFIER NOT NULL,
        service_code      VARCHAR(50)      NOT NULL,
        service_name      NVARCHAR(100)    NOT NULL,
        service_category  VARCHAR(50)      NOT NULL,
        required_fields   NVARCHAR(255)    NOT NULL,
        min_amount        DECIMAL(19,2)    NOT NULL,
        max_amount        DECIMAL(19,2)    NOT NULL,
        active            BIT              NOT NULL CONSTRAINT DF_SERVICE_active DEFAULT 1,
        inquiry_supported BIT              NOT NULL CONSTRAINT DF_SERVICE_inquiry DEFAULT 0,
        created_at        DATETIME2(0)     NOT NULL CONSTRAINT DF_SERVICE_created_at DEFAULT SYSUTCDATETIME(),
        updated_at        DATETIME2(0)     NOT NULL CONSTRAINT DF_SERVICE_updated_at DEFAULT SYSUTCDATETIME(),
        CONSTRAINT FK_SERVICE_BILLER FOREIGN KEY (biller_id) REFERENCES dbo.biller (biller_id),
        CONSTRAINT UQ_SERVICE_biller_code UNIQUE (biller_id, service_code),
        CONSTRAINT CK_SERVICE_amounts CHECK (min_amount >= 0.00 AND min_amount <= max_amount),
        CONSTRAINT CK_SERVICE_fields CHECK (LEN(LTRIM(RTRIM(required_fields))) > 0)
    );

    CREATE INDEX IX_SERVICE_biller_active ON dbo.service (biller_id, active);
END;
GO

IF OBJECT_ID(N'dbo.callback_event', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.callback_event (
        event_id          UNIQUEIDENTIFIER NOT NULL PRIMARY KEY,
        event_key         VARCHAR(128)     NOT NULL UNIQUE,
        external_event_id VARCHAR(128)     NULL,
        payment_reference VARCHAR(64)      NOT NULL,
        provider_code     VARCHAR(50)      NOT NULL,
        outcome           VARCHAR(20)      NOT NULL,
        processing_status VARCHAR(20)      NOT NULL,
        payload_hash      VARCHAR(64)      NOT NULL,
        reason_code       VARCHAR(64)      NULL,
        conflict_flag     BIT              NOT NULL CONSTRAINT DF_CALLBACK_conflict DEFAULT 0,
        received_at       DATETIME2(0)     NOT NULL,
        processed_at      DATETIME2(0)     NOT NULL,
        CONSTRAINT CK_CALLBACK_outcome CHECK
            (outcome IN ('CONFIRMED', 'ACCEPTED', 'REFUSED', 'UNKNOWN', 'UNMAPPED')),
        CONSTRAINT CK_CALLBACK_status CHECK
            (processing_status IN ('PROCESSED', 'DUPLICATE', 'IGNORED', 'REJECTED'))
    );

    CREATE INDEX IX_CALLBACK_payment ON dbo.callback_event (payment_reference, received_at DESC);
END;
GO
