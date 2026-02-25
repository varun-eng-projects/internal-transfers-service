package com.example.internaltransfers.accounts;

import com.example.internaltransfers.money.Money;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "accounts")
public class Account {
    @Id
    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(name = "balance", precision = 19, scale = 5, nullable = false)
    private BigDecimal balance;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Account() {
    }

    public Account(Long accountId, BigDecimal initialBalance) {
        this.accountId = accountId;
        this.balance = Money.normalize(initialBalance);
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getAccountId() {
        return accountId;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void credit(BigDecimal amount) {
        this.balance = Money.normalize(this.balance.add(Money.normalize(amount)));
    }

    public void debit(BigDecimal amount) {
        this.balance = Money.normalize(this.balance.subtract(Money.normalize(amount)));
    }
}

