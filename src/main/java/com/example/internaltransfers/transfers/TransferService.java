package com.example.internaltransfers.transfers;

import com.example.internaltransfers.accounts.Account;
import com.example.internaltransfers.accounts.AccountRepository;
import com.example.internaltransfers.error.AccountNotFoundException;
import com.example.internaltransfers.error.IdempotencyKeyConflictException;
import com.example.internaltransfers.error.InsufficientFundsException;
import com.example.internaltransfers.error.InvalidTransferException;
import com.example.internaltransfers.ledger.EntryType;
import com.example.internaltransfers.ledger.LedgerEntry;
import com.example.internaltransfers.ledger.LedgerEntryRepository;
import com.example.internaltransfers.money.Money;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

@Service
public class TransferService {
    private final AccountRepository accountRepository;
    private final TransferTransactionRepository transactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final TransactionTemplate transactionTemplate;

    /**
     * In-memory cache of processed idempotency keys.
     * Key: "sourceAccountId:idempotencyKey", Value: SHA-256 request hash.
     *
     * <p>
     * Bounded to 10,000 entries with a 1-hour TTL to prevent unbounded
     * memory growth. The database remains the authoritative source of truth.
     */
    private final Cache<String, byte[]> processedKeys = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofHours(1))
            .build();

    public TransferService(
            AccountRepository accountRepository,
            TransferTransactionRepository transactionRepository,
            LedgerEntryRepository ledgerEntryRepository,
            TransactionTemplate transactionTemplate) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Executes an internal fund transfer between two accounts.
     *
     * <p>
     * The method is deliberately NOT annotated with {@code @Transactional}.
     * Step 1 (validation and in-memory cache check) runs outside any transaction
     * to avoid holding a DB connection for pure in-memory work. Only the DB
     * operations (steps 2–6) run inside a programmatic transaction via
     * {@link TransactionTemplate}, and the cache is populated (step 7) only
     * after the transaction commits successfully.
     */
    public void submitTransfer(long sourceAccountId, long destinationAccountId,
            BigDecimal amount, String idempotencyKey) {

        BigDecimal normalizedAmount = Money.normalize(amount);
        validateBasicTransfer(sourceAccountId, destinationAccountId, normalizedAmount);

        Idempotency idempotency = prepareIdempotency(
                sourceAccountId, destinationAccountId, normalizedAmount, idempotencyKey);
        if (idempotency != null && idempotency.alreadyProcessedInMemory()) {
            return;
        }

        transactionTemplate.executeWithoutResult(status ->
                processTransferInDatabase(sourceAccountId, destinationAccountId, normalizedAmount, idempotency));

        if (idempotency != null) {
            processedKeys.put(cacheKey(sourceAccountId, idempotency.key()), idempotency.requestHash());
        }
    }

    // ── Private helpers ──────────────────────────────────────────────────

    /** Builds the composite cache key: "sourceAccountId:idempotencyKey". */
    private static String cacheKey(long sourceAccountId, String idempotencyKey) {
        return sourceAccountId + ":" + idempotencyKey;
    }

    private static void validateBasicTransfer(long sourceAccountId, long destinationAccountId,
            BigDecimal normalizedAmount) {
        if (sourceAccountId == destinationAccountId) {
            throw new InvalidTransferException("Source and destination accounts must be different.");
        }
        if (normalizedAmount.signum() <= 0) {
            throw new InvalidTransferException("Amount must be greater than 0.");
        }
    }

    private Idempotency prepareIdempotency(
            long sourceAccountId,
            long destinationAccountId,
            BigDecimal normalizedAmount,
            String rawIdempotencyKey) {
        String normalizedKey = normalizeIdempotencyKey(rawIdempotencyKey);
        if (normalizedKey == null) {
            return null;
        }
        if (normalizedKey.isEmpty()) {
            throw new InvalidTransferException("Idempotency-Key must not be blank when provided.");
        }
        if (normalizedKey.length() > 128) {
            throw new InvalidTransferException("Idempotency-Key must be at most 128 characters.");
        }

        byte[] requestHash = hashRequest(sourceAccountId, destinationAccountId, normalizedAmount);
        byte[] cachedHash = processedKeys.getIfPresent(cacheKey(sourceAccountId, normalizedKey));
        if (cachedHash != null) {
            if (!Arrays.equals(cachedHash, requestHash)) {
                throw new IdempotencyKeyConflictException(sourceAccountId, normalizedKey);
            }
            return new Idempotency(normalizedKey, requestHash, true);
        }
        return new Idempotency(normalizedKey, requestHash, false);
    }

    private void processTransferInDatabase(
            long sourceAccountId,
            long destinationAccountId,
            BigDecimal normalizedAmount,
            Idempotency idempotency) {

        LockedAccounts accounts = lockAccountsInOrder(sourceAccountId, destinationAccountId);
        Account source = accounts.source();
        Account destination = accounts.destination();

        if (idempotency != null && isIdempotentRetry(sourceAccountId, idempotency)) {
            return;
        }

        if (source.getBalance().compareTo(normalizedAmount) < 0) {
            throw new InsufficientFundsException(sourceAccountId);
        }

        source.debit(normalizedAmount);
        destination.credit(normalizedAmount);

        TransferTransaction savedTx = recordTransaction(
                sourceAccountId, destinationAccountId, normalizedAmount, idempotency);

        recordLedgerEntries(savedTx, sourceAccountId, destinationAccountId,
                normalizedAmount, source.getBalance(), destination.getBalance());
    }

    /**
     * Acquires pessimistic write locks on both accounts, always locking the
     * lower ID first to prevent deadlocks when concurrent transfers involve
     * the same pair of accounts in opposite directions.
     *
     * @return locked accounts aligned as (source, destination)
     */
    private LockedAccounts lockAccountsInOrder(long sourceAccountId, long destinationAccountId) {
        long firstId = Math.min(sourceAccountId, destinationAccountId);
        long secondId = Math.max(sourceAccountId, destinationAccountId);

        Account first = accountRepository.findForUpdate(firstId)
                .orElseThrow(() -> new AccountNotFoundException(firstId));
        Account second = accountRepository.findForUpdate(secondId)
                .orElseThrow(() -> new AccountNotFoundException(secondId));

        Account source = (sourceAccountId == firstId) ? first : second;
        Account destination = (destinationAccountId == firstId) ? first : second;
        return new LockedAccounts(source, destination);
    }

    /**
     * Checks whether a transfer with the given idempotency key was already
     * processed in the database. If so, validates that the request payload
     * matches and returns {@code true} to short-circuit. Throws on hash
     * mismatch (reuse of key with different payload).
     *
     * @return {@code true} if the request was already processed (safe retry)
     */
    private boolean isIdempotentRetry(long sourceAccountId, Idempotency idempotency) {
        Optional<TransferTransaction> existing = transactionRepository
                .findBySourceAccountIdAndIdempotencyKey(sourceAccountId, idempotency.key());
        if (existing.isPresent()) {
            ensureSameRequestOrThrow(existing.get(), idempotency.requestHash());
            return true;
        }
        return false;
    }

    private TransferTransaction recordTransaction(long sourceAccountId, long destinationAccountId,
            BigDecimal amount, Idempotency idempotency) {
        if (idempotency == null) {
            return transactionRepository.save(
                    TransferTransaction.create(sourceAccountId, destinationAccountId, amount));
        }

        return transactionRepository.save(TransferTransaction.createWithIdempotency(
                sourceAccountId,
                destinationAccountId,
                amount,
                idempotency.key(),
                idempotency.requestHash()));
    }

    /**
     * Creates two append-only ledger entries for the completed transfer:
     * a DEBIT on the source account and a CREDIT on the destination account,
     * each capturing the account's balance snapshot after the transfer.
     */
    private void recordLedgerEntries(TransferTransaction tx, long sourceAccountId, long destinationAccountId,
            BigDecimal amount, BigDecimal sourceBalanceAfter, BigDecimal destBalanceAfter) {
        ledgerEntryRepository.save(LedgerEntry.create(
                tx.getTransactionId(), sourceAccountId, EntryType.DEBIT, amount, sourceBalanceAfter));
        ledgerEntryRepository.save(LedgerEntry.create(
                tx.getTransactionId(), destinationAccountId, EntryType.CREDIT, amount, destBalanceAfter));
    }

    // ── Idempotency utilities ────────────────────────────────────────────

    /** Trims the idempotency key, returning {@code null} if absent. */
    private static String normalizeIdempotencyKey(String idempotencyKey) {
        return idempotencyKey == null ? null : idempotencyKey.trim();
    }

    /**
     * Throws if the existing transaction's hash doesn't match the current request.
     */
    private static void ensureSameRequestOrThrow(TransferTransaction existing, byte[] requestHash) {
        byte[] existingHash = existing.getRequestHash();
        if (existingHash == null || requestHash == null || !Arrays.equals(existingHash, requestHash)) {
            throw new IdempotencyKeyConflictException(existing.getSourceAccountId(), existing.getIdempotencyKey());
        }
    }

    /**
     * Produces a SHA-256 fingerprint of the transfer parameters for idempotency
     * conflict detection.
     */
    private static byte[] hashRequest(long sourceAccountId, long destinationAccountId, BigDecimal amount) {
        String canonical = sourceAccountId + ":" + destinationAccountId + ":" + amount.toPlainString();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available.", ex);
        }
    }

    private record LockedAccounts(Account source, Account destination) {
    }

    private record Idempotency(String key, byte[] requestHash, boolean alreadyProcessedInMemory) {
    }
}
