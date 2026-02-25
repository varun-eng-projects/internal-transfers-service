-- ============================================================================
-- payment_processing schema - run this once against a fresh database
-- ============================================================================
-- Combines V1__init.sql + V2__add_idempotency.sql + V3__add_ledger_entries.sql

CREATE TABLE IF NOT EXISTS accounts (
    account_id BIGINT NOT NULL,
    balance DECIMAL(19, 5) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    PRIMARY KEY (account_id),
    CHECK (balance >= 0)
);

CREATE TABLE IF NOT EXISTS transfer_transactions (
    transaction_id CHAR(36) NOT NULL,
    source_account_id BIGINT NOT NULL,
    destination_account_id BIGINT NOT NULL,
    amount DECIMAL(19, 5) NOT NULL,
    idempotency_key VARCHAR(128) NULL,
    request_hash BINARY(32) NULL,
    created_at TIMESTAMP NOT NULL,
    PRIMARY KEY (transaction_id),
    CONSTRAINT fk_tx_source_account FOREIGN KEY (source_account_id) REFERENCES accounts (account_id),
    CONSTRAINT fk_tx_destination_account FOREIGN KEY (destination_account_id) REFERENCES accounts (account_id),
    CONSTRAINT chk_tx_idempotency_hash CHECK (
        idempotency_key IS NULL
        OR request_hash IS NOT NULL
    ),
    CHECK (amount > 0)
);

CREATE INDEX idx_tx_source_created_at ON transfer_transactions (source_account_id, created_at);

CREATE INDEX idx_tx_destination_created_at ON transfer_transactions (
    destination_account_id,
    created_at
);

CREATE UNIQUE INDEX ux_tx_idempotency ON transfer_transactions (
    source_account_id,
    idempotency_key
);

CREATE TABLE IF NOT EXISTS ledger_entries (
    entry_id BIGINT AUTO_INCREMENT NOT NULL,
    transaction_id CHAR(36) NOT NULL,
    account_id BIGINT NOT NULL,
    entry_type VARCHAR(6) NOT NULL,
    amount DECIMAL(19, 5) NOT NULL,
    balance_after DECIMAL(19, 5) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    PRIMARY KEY (entry_id),
    CONSTRAINT fk_ledger_transaction FOREIGN KEY (transaction_id) REFERENCES transfer_transactions (transaction_id),
    CONSTRAINT fk_ledger_account FOREIGN KEY (account_id) REFERENCES accounts (account_id),
    CHECK (amount > 0),
    CHECK (balance_after >= 0)
);

CREATE INDEX idx_ledger_account_created ON ledger_entries (account_id, created_at);