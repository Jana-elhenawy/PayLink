-- PayLink: track whether a payment's wallet hold has already been released.
-- Ensures RefundService never issues a duplicate release for payments refused synchronously.

IF COL_LENGTH(N'dbo.payments', N'hold_released') IS NULL
BEGIN
    ALTER TABLE dbo.payments
        ADD hold_released BIT NOT NULL
            CONSTRAINT DF_payments_hold_released DEFAULT 0;
END;
GO
