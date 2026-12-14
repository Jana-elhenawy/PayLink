IF NOT EXISTS (SELECT 1 FROM sys.databases WHERE name = N'PayLink')
BEGIN
    CREATE DATABASE [PayLink];
END;
GO
