package com.example.internaltransfers.transfers;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TransferTransactionRepository extends JpaRepository<TransferTransaction, String> {
    Optional<TransferTransaction> findBySourceAccountIdAndIdempotencyKey(Long sourceAccountId, String idempotencyKey);
}
