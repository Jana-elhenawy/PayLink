/* Idempotent seed data for the PayLink Biller Catalog (ElectroCo, AquaCo, TopUpNet).
   Safe to run on fresh and existing development databases: skips any biller or service
   that already exists and stores no credentials or secrets. */

IF NOT EXISTS (SELECT 1 FROM dbo.biller WHERE biller_code = 'ELECTROCO')
BEGIN
    INSERT INTO dbo.biller (biller_id, biller_code, biller_name, biller_type, provider_code, active)
    VALUES (NEWID(), 'ELECTROCO', N'ElectroCo', 'UTILITY', 'ELECTROCO', 1);
END;
GO

IF NOT EXISTS (SELECT 1 FROM dbo.biller WHERE biller_code = 'AQUACO')
BEGIN
    INSERT INTO dbo.biller (biller_id, biller_code, biller_name, biller_type, provider_code, active)
    VALUES (NEWID(), 'AQUACO', N'AquaCo', 'UTILITY', 'AQUACO', 1);
END;
GO

IF NOT EXISTS (SELECT 1 FROM dbo.biller WHERE biller_code = 'TOPUPNET')
BEGIN
    INSERT INTO dbo.biller (biller_id, biller_code, biller_name, biller_type, provider_code, active)
    VALUES (NEWID(), 'TOPUPNET', N'TopUpNet', 'MOBILE', 'TOPUPNET', 1);
END;
GO

IF NOT EXISTS (
    SELECT 1
    FROM dbo.service s
    INNER JOIN dbo.biller b ON s.biller_id = b.biller_id
    WHERE b.biller_code = 'ELECTROCO' AND s.service_code = 'ELECTRICITY'
)
BEGIN
    INSERT INTO dbo.service (
        service_id, biller_id, service_code, service_name, service_category,
        required_fields, min_amount, max_amount, active, inquiry_supported
    )
    SELECT
        NEWID(), b.biller_id, 'ELECTRICITY', N'Electricity Bill', 'UTILITY',
        N'METER_NUMBER', 5.00, 10000.00, 1, 1
    FROM dbo.biller b
    WHERE b.biller_code = 'ELECTROCO';
END;
GO

IF NOT EXISTS (
    SELECT 1
    FROM dbo.service s
    INNER JOIN dbo.biller b ON s.biller_id = b.biller_id
    WHERE b.biller_code = 'AQUACO' AND s.service_code = 'WATER'
)
BEGIN
    INSERT INTO dbo.service (
        service_id, biller_id, service_code, service_name, service_category,
        required_fields, min_amount, max_amount, active, inquiry_supported
    )
    SELECT
        NEWID(), b.biller_id, 'WATER', N'Water Bill', 'UTILITY',
        N'ACCOUNT_NUMBER', 5.00, 10000.00, 1, 1
    FROM dbo.biller b
    WHERE b.biller_code = 'AQUACO';
END;
GO

IF NOT EXISTS (
    SELECT 1
    FROM dbo.service s
    INNER JOIN dbo.biller b ON s.biller_id = b.biller_id
    WHERE b.biller_code = 'TOPUPNET' AND s.service_code = 'MOBILE_TOPUP'
)
BEGIN
    INSERT INTO dbo.service (
        service_id, biller_id, service_code, service_name, service_category,
        required_fields, min_amount, max_amount, active, inquiry_supported
    )
    SELECT
        NEWID(), b.biller_id, 'MOBILE_TOPUP', N'Mobile Top-up', 'MOBILE_TOPUP',
        N'MOBILE_NUMBER', 5.00, 1000.00, 1, 0
    FROM dbo.biller b
    WHERE b.biller_code = 'TOPUPNET';
END;
GO
