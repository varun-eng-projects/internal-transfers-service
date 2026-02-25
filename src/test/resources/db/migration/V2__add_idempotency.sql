ALTER TABLE transfer_transactions
ADD COLUMN idempotency_key VARCHAR(128) NULL;

ALTER TABLE transfer_transactions
ADD COLUMN request_hash BINARY(32) NULL;

ALTER TABLE transfer_transactions
ADD CONSTRAINT chk_tx_idempotency_hash CHECK (
    idempotency_key IS NULL
    OR request_hash IS NOT NULL
);

CREATE UNIQUE INDEX ux_tx_idempotency ON transfer_transactions (
    source_account_id,
    idempotency_key
);