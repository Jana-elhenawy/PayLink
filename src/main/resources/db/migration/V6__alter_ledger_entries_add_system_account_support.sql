/* Forward migration: extend ledger_entries for AMB-32 system-account support.
   V3 (committed) created wallet-only ledger_entries; do not rewrite V3.
   This preserves existing data and allows exactly one owner: wallet XOR system account. */
ALTER TABLE dbo.ledger_entries
    ADD system_account_id INT NULL;
GO

ALTER TABLE dbo.ledger_entries
    ALTER COLUMN wallet_id INT NULL;
GO

ALTER TABLE dbo.ledger_entries
    ADD CONSTRAINT FK_ledger_entries_system_account
        FOREIGN KEY (system_account_id) REFERENCES dbo.system_accounts (system_account_id);
GO

ALTER TABLE dbo.ledger_entries
    ADD CONSTRAINT CK_ledger_entries_owner_xor CHECK (
        (wallet_id IS NOT NULL AND system_account_id IS NULL)
        OR (wallet_id IS NULL AND system_account_id IS NOT NULL)
    );
GO

CREATE INDEX IX_ledger_entries_system_account_created_at
    ON dbo.ledger_entries (system_account_id, created_at DESC)
    WHERE system_account_id IS NOT NULL;
GO
