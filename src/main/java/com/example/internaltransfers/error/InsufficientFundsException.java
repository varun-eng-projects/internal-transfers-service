package com.example.internaltransfers.error;

public class InsufficientFundsException extends RuntimeException {
    private final long accountId;

    public InsufficientFundsException(long accountId) {
        super("Insufficient funds for account: " + accountId);
        this.accountId = accountId;
    }

    public long getAccountId() {
        return accountId;
    }
}

