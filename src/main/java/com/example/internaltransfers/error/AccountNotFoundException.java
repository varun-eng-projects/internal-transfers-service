package com.example.internaltransfers.error;

public class AccountNotFoundException extends RuntimeException {
    private final long accountId;

    public AccountNotFoundException(long accountId) {
        super("Account not found: " + accountId);
        this.accountId = accountId;
    }

    public long getAccountId() {
        return accountId;
    }
}

