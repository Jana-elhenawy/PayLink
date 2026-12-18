-- PayLink Part 1: Payment Core Schema (Microsoft SQL Server / T-SQL)
-- Aligned with Jana's schema standard: INT IDENTITY(1,1) internal IDs and DECIMAL(18, 2) money.
-- Note: user_id and wallet_id correspond to USER_ACCOUNT(user_id) and WALLET(wallet_id)
-- when Wallet/Database migrations are integrated.

CREATE TABLE payments (
    id INT IDENTITY(1,1) NOT NULL,
    reference VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    user_id INT NOT NULL,
    wallet_id INT NOT NULL,
    biller_code VARCHAR(50) NOT NULL,
    service_code VARCHAR(50) NOT NULL,
    account_identifier VARCHAR(100) NOT NULL,
    bill_amount DECIMAL(18, 2) NOT NULL,
    fee_amount DECIMAL(18, 2) NOT NULL,
    total_amount DECIMAL(18, 2) NOT NULL,
    status VARCHAR(30) NOT NULL,
    hold_reference VARCHAR(64) NULL,
    hold_released BIT NOT NULL CONSTRAINT df_payments_hold_released DEFAULT 0,
    biller_transaction_reference VARCHAR(100) NULL,
    biller_error_code VARCHAR(64) NULL,
    reason_code VARCHAR(64) NULL,
    reason_message VARCHAR(255) NULL,
    unknown_since DATETIME2 NULL,
    created_at DATETIME2 NOT NULL,
    updated_at DATETIME2 NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_payments PRIMARY KEY (id),
    CONSTRAINT uk_payments_reference UNIQUE (reference),
    CONSTRAINT uk_payments_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT ck_payments_bill_amount_positive CHECK (bill_amount > 0),
    CONSTRAINT ck_payments_fee_amount_non_negative CHECK (fee_amount >= 0),
    CONSTRAINT ck_payments_total_amount_consistent CHECK (total_amount = bill_amount + fee_amount)
);

CREATE INDEX ix_payments_user_id_created_at ON payments (user_id, created_at DESC);
CREATE INDEX ix_payments_wallet_id ON payments (wallet_id);
CREATE INDEX ix_payments_status ON payments (status);

CREATE TABLE payment_state_transitions (
    id INT IDENTITY(1,1) NOT NULL,
    payment_id INT NOT NULL,
    from_state VARCHAR(30) NULL,
    to_state VARCHAR(30) NOT NULL,
    trigger_event VARCHAR(100) NOT NULL,
    reason VARCHAR(255) NULL,
    transitioned_at DATETIME2 NOT NULL,
    CONSTRAINT pk_payment_state_transitions PRIMARY KEY (id),
    CONSTRAINT fk_payment_state_transitions_payment
        FOREIGN KEY (payment_id) REFERENCES payments (id)
);

CREATE INDEX ix_payment_state_transitions_payment_time
    ON payment_state_transitions (payment_id, transitioned_at ASC);
