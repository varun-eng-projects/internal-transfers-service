package com.example.internaltransfers.ledger;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {
    List<LedgerEntry> findByTransactionIdOrderByEntryIdAsc(String transactionId);

    List<LedgerEntry> findByAccountIdOrderByEntryIdAsc(long accountId);
}
