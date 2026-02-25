CREATE TABLE ledger_entries (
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