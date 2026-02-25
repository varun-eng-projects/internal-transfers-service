package com.example.internaltransfers.transfers;

import com.example.internaltransfers.money.Money;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;

@Entity
@Table(name = "transfer_transactions")
public class TransferTransaction {
    @Id
    @Column(name = "transaction_id", nullable = false, length = 36)
    private String transactionId;

    @Column(name = "source_account_id", nullable = false)
    private Long sourceAccountId;

    @Column(name = "destination_account_id", nullable = false)
    private Long destinationAccountId;

    @Column(name = "amount", precision = 19, scale = 5, nullable = false)
    private BigDecimal amount;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "request_hash", columnDefinition = "BINARY(32)")
    private byte[] requestHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TransferTransaction() {
    }

    public static TransferTransaction create(long sourceAccountId, long destinationAccountId, BigDecimal amount) {
        TransferTransaction tx = new TransferTransaction();
        tx.transactionId = UUID.randomUUID().toString();
        tx.sourceAccountId = sourceAccountId;
        tx.destinationAccountId = destinationAccountId;
        tx.amount = Money.normalize(amount);
        return tx;
    }

    public static TransferTransaction createWithIdempotency(
            long sourceAccountId,
            long destinationAccountId,
            BigDecimal amount,
            String idempotencyKey,
            byte[] requestHash
    ) {
        TransferTransaction tx = create(sourceAccountId, destinationAccountId, amount);
        tx.idempotencyKey = idempotencyKey;
        tx.requestHash = requestHash;
        return tx;
    }

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
    }

    public String getTransactionId() {
        return transactionId;
    }

    public Long getSourceAccountId() {
        return sourceAccountId;
    }

    public Long getDestinationAccountId() {
        return destinationAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public byte[] getRequestHash() {
        return requestHash == null ? null : Arrays.copyOf(requestHash, requestHash.length);
    }

    public String getRequestHashHex() {
        if (requestHash == null) {
            return null;
        }
        return HexFormat.of().formatHex(requestHash);
    }
}
