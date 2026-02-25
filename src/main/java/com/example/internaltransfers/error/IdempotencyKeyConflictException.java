package com.example.internaltransfers.error;

public class IdempotencyKeyConflictException extends RuntimeException {
    private final long sourceAccountId;
    private final String idempotencyKey;

    public IdempotencyKeyConflictException(long sourceAccountId, String idempotencyKey) {
        super("Idempotency-Key was already used with a different request for source account: " + sourceAccountId);
        this.sourceAccountId = sourceAccountId;
        this.idempotencyKey = idempotencyKey;
    }

    public long getSourceAccountId() {
        return sourceAccountId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }
}

