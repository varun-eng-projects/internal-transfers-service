package com.example.internaltransfers.error;

public class AccountAlreadyExistsException extends RuntimeException {
    private final long accountId;

    public AccountAlreadyExistsException(long accountId) {
        super("Account already exists: " + accountId);
        this.accountId = accountId;
    }

    public long getAccountId() {
        return accountId;
    }
}

