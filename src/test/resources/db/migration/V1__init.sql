CREATE TABLE accounts (
    account_id BIGINT NOT NULL,
    balance DECIMAL(19, 5) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    PRIMARY KEY (account_id),
    CHECK (balance >= 0)
);

CREATE TABLE transfer_transactions (
    transaction_id CHAR(36) NOT NULL,
    source_account_id BIGINT NOT NULL,
    destination_account_id BIGINT NOT NULL,
    amount DECIMAL(19, 5) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    PRIMARY KEY (transaction_id),
    CONSTRAINT fk_tx_source_account FOREIGN KEY (source_account_id) REFERENCES accounts (account_id),
    CONSTRAINT fk_tx_destination_account FOREIGN KEY (destination_account_id) REFERENCES accounts (account_id),
    CHECK (amount > 0)
);

CREATE INDEX idx_tx_source_created_at ON transfer_transactions (source_account_id, created_at);

CREATE INDEX idx_tx_destination_created_at ON transfer_transactions (
    destination_account_id,
    created_at
);
