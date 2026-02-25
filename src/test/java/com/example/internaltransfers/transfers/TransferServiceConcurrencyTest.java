package com.example.internaltransfers.transfers;

import com.example.internaltransfers.accounts.AccountService;
import com.example.internaltransfers.error.InsufficientFundsException;
import com.example.internaltransfers.ledger.EntryType;
import com.example.internaltransfers.ledger.LedgerEntry;
import com.example.internaltransfers.ledger.LedgerEntryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class TransferServiceConcurrencyTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private TransferService transferService;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Test
    void concurrentDebitsDoNotOverdraft() throws Exception {
        long sourceId = 91001;
        long destAId = 91002;
        long destBId = 91003;

        accountService.createAccount(sourceId, new BigDecimal("10.00000"));
        accountService.createAccount(destAId, new BigDecimal("0.00000"));
        accountService.createAccount(destBId, new BigDecimal("0.00000"));

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Callable<Throwable> transferA = () -> {
                startGate.await();
                try {
                    transferService.submitTransfer(sourceId, destAId, new BigDecimal("7.00000"), "concurrent-overdraft");
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            };
            Callable<Throwable> transferB = () -> {
                startGate.await();
                try {
                    transferService.submitTransfer(sourceId, destBId, new BigDecimal("7.00000"), "concurrent-overdraft-2");
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            };

            Future<Throwable> f1 = pool.submit(transferA);
            Future<Throwable> f2 = pool.submit(transferB);
            startGate.countDown();

            Throwable t1 = getOrThrow(f1);
            Throwable t2 = getOrThrow(f2);

            int successes = (t1 == null ? 1 : 0) + (t2 == null ? 1 : 0);
            assertEquals(1, successes, "Exactly one transfer should succeed due to insufficient funds.");

            Throwable failure = (t1 == null) ? t2 : t1;
            assertNotNull(failure, "One transfer should fail.");
            assertInstanceOf(InsufficientFundsException.class, failure);

            assertEquals("3.00000", accountService.getAccount(sourceId).getBalance().toPlainString());

            BigDecimal destABalance = accountService.getAccount(destAId).getBalance();
            BigDecimal destBBalance = accountService.getAccount(destBId).getBalance();
            assertEquals(new BigDecimal("7.00000"), destABalance.add(destBBalance));

            // Ledger: exactly one DEBIT entry on source.
            List<LedgerEntry> sourceEntries = ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(sourceId);
            assertEquals(1, sourceEntries.size());
            assertEquals(EntryType.DEBIT, sourceEntries.get(0).getEntryType());
            assertEquals(new BigDecimal("7.00000"), sourceEntries.get(0).getAmount());

            // Ledger: exactly one CREDIT entry across the two destinations.
            int credits = ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(destAId).size()
                    + ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(destBId).size();
            assertEquals(1, credits);
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void concurrentIdempotentRetriesOnlyPostOnce() throws Exception {
        long sourceId = 92001;
        long destId = 92002;

        accountService.createAccount(sourceId, new BigDecimal("50.00000"));
        accountService.createAccount(destId, new BigDecimal("0.00000"));

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Callable<Throwable> call1 = () -> {
                startGate.await();
                try {
                    transferService.submitTransfer(sourceId, destId, new BigDecimal("10.00000"), "idem-concurrent-1");
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            };
            Callable<Throwable> call2 = () -> {
                startGate.await();
                try {
                    transferService.submitTransfer(sourceId, destId, new BigDecimal("10.00000"), "idem-concurrent-1");
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            };

            Future<Throwable> f1 = pool.submit(call1);
            Future<Throwable> f2 = pool.submit(call2);
            startGate.countDown();

            Throwable t1 = getOrThrow(f1);
            Throwable t2 = getOrThrow(f2);
            assertEquals(null, t1);
            assertEquals(null, t2);

            assertEquals("40.00000", accountService.getAccount(sourceId).getBalance().toPlainString());
            assertEquals("10.00000", accountService.getAccount(destId).getBalance().toPlainString());

            List<LedgerEntry> sourceEntries = ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(sourceId);
            List<LedgerEntry> destEntries = ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(destId);
            assertEquals(1, sourceEntries.size());
            assertEquals(1, destEntries.size());
            assertEquals(EntryType.DEBIT, sourceEntries.get(0).getEntryType());
            assertEquals(EntryType.CREDIT, destEntries.get(0).getEntryType());
            assertEquals(sourceEntries.get(0).getTransactionId(), destEntries.get(0).getTransactionId());
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void concurrentTransfersWithSharedIntermediateAccountSerializeCorrectly() throws Exception {
        long accountA = 95001;
        long accountB = 95002;
        long accountC = 95003;

        accountService.createAccount(accountA, new BigDecimal("50.00000"));
        accountService.createAccount(accountB, new BigDecimal("20.00000"));
        accountService.createAccount(accountC, new BigDecimal("0.00000"));

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Callable<Throwable> transferAB = () -> {
                startGate.await();
                try {
                    transferService.submitTransfer(accountA, accountB, new BigDecimal("10.00000"), "a-b");
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            };
            Callable<Throwable> transferBC = () -> {
                startGate.await();
                try {
                    transferService.submitTransfer(accountB, accountC, new BigDecimal("7.00000"), "b-c");
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            };

            Future<Throwable> f1 = pool.submit(transferAB);
            Future<Throwable> f2 = pool.submit(transferBC);
            startGate.countDown();

            Throwable t1 = getOrThrow(f1);
            Throwable t2 = getOrThrow(f2);
            assertEquals(null, t1);
            assertEquals(null, t2);

            // Final state is deterministic regardless of commit order.
            assertEquals("40.00000", accountService.getAccount(accountA).getBalance().toPlainString());
            assertEquals("23.00000", accountService.getAccount(accountB).getBalance().toPlainString());
            assertEquals("7.00000", accountService.getAccount(accountC).getBalance().toPlainString());

            // Ledger must show that B has both a CREDIT (from A) and a DEBIT (to C).
            List<LedgerEntry> aEntries = ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(accountA);
            assertEquals(1, aEntries.size());
            assertEquals(EntryType.DEBIT, aEntries.get(0).getEntryType());
            assertEquals(new BigDecimal("10.00000"), aEntries.get(0).getAmount());

            List<LedgerEntry> cEntries = ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(accountC);
            assertEquals(1, cEntries.size());
            assertEquals(EntryType.CREDIT, cEntries.get(0).getEntryType());
            assertEquals(new BigDecimal("7.00000"), cEntries.get(0).getAmount());

            String txIdAB = aEntries.get(0).getTransactionId();
            String txIdBC = cEntries.get(0).getTransactionId();
            assertTrue(!txIdAB.equals(txIdBC));

            List<LedgerEntry> abEntries = ledgerEntryRepository.findByTransactionIdOrderByEntryIdAsc(txIdAB);
            assertEquals(2, abEntries.size());

            List<LedgerEntry> bcEntries = ledgerEntryRepository.findByTransactionIdOrderByEntryIdAsc(txIdBC);
            assertEquals(2, bcEntries.size());

            List<LedgerEntry> bEntries = ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(accountB);
            assertEquals(2, bEntries.size());

            boolean hasCreditFromA = bEntries.stream().anyMatch(e ->
                    e.getEntryType() == EntryType.CREDIT
                            && new BigDecimal("10.00000").equals(e.getAmount())
                            && txIdAB.equals(e.getTransactionId()));
            boolean hasDebitToC = bEntries.stream().anyMatch(e ->
                    e.getEntryType() == EntryType.DEBIT
                            && new BigDecimal("7.00000").equals(e.getAmount())
                            && txIdBC.equals(e.getTransactionId()));
            assertTrue(hasCreditFromA);
            assertTrue(hasDebitToC);
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private static Throwable getOrThrow(Future<Throwable> future) throws InterruptedException {
        try {
            return future.get(5, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            return ex.getCause();
        } catch (java.util.concurrent.TimeoutException ex) {
            throw new AssertionError("Timed out waiting for concurrent operation to complete.", ex);
        }
    }
}
