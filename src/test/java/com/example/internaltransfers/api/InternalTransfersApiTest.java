package com.example.internaltransfers.api;

import com.example.internaltransfers.ledger.EntryType;
import com.example.internaltransfers.ledger.LedgerEntry;
import com.example.internaltransfers.ledger.LedgerEntryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class InternalTransfersApiTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    // ── Happy Path ───────────────────────────────────────────────────────

    @Test
    void createQueryAndTransferFlow() throws Exception {
        postJson("/accounts", "{\"account_id\":123,\"initial_balance\":\"100.23344\"}")
                .andExpect(status().isCreated());

        postJson("/accounts", "{\"account_id\":456,\"initial_balance\":\"0.00000\"}")
                .andExpect(status().isCreated());

        getJson("/accounts/123")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account_id").value(123))
                .andExpect(jsonPath("$.balance").value("100.23344"));

        postJson("/transactions", "{\"source_account_id\":123,\"destination_account_id\":456,\"amount\":\"10.00000\"}")
                .andExpect(status().isCreated());

        getJson("/accounts/123")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("90.23344"));

        getJson("/accounts/456")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("10.00000"));
    }

    // ── Account Creation Validation ──────────────────────────────────────

    @Test
    void duplicateAccountReturns409() throws Exception {
        postJson("/accounts", "{\"account_id\":777,\"initial_balance\":\"0.00000\"}")
                .andExpect(status().isCreated());

        postJson("/accounts", "{\"account_id\":777,\"initial_balance\":\"0.00000\"}")
                .andExpect(status().isConflict());
    }

    @Test
    void createAccountWithNullAccountIdReturns400() throws Exception {
        postJson("/accounts", "{\"initial_balance\":\"10.00000\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void createAccountWithNullInitialBalanceReturns400() throws Exception {
        postJson("/accounts", "{\"account_id\":9001}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void createAccountWithNegativeBalanceReturns400() throws Exception {
        postJson("/accounts", "{\"account_id\":9002,\"initial_balance\":\"-5.00000\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void createAccountWithZeroAccountIdReturns400() throws Exception {
        postJson("/accounts", "{\"account_id\":0,\"initial_balance\":\"10.00000\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void createAccountWithNegativeAccountIdReturns400() throws Exception {
        postJson("/accounts", "{\"account_id\":-1,\"initial_balance\":\"10.00000\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        postJson("/accounts", "{not valid json}")
                .andExpect(status().isBadRequest());
    }

    // ── Account Query ────────────────────────────────────────────────────

    @Test
    void accountNotFoundReturns404() throws Exception {
        getJson("/accounts/424242")
                .andExpect(status().isNotFound());
    }

    // ── Transaction Validation ───────────────────────────────────────────

    @Test
    void sameAccountTransferReturns400() throws Exception {
        postJson("/transactions", "{\"source_account_id\":1,\"destination_account_id\":1,\"amount\":\"1.00000\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void tooManyFractionalDigitsReturns400() throws Exception {
        postJson("/transactions", "{\"source_account_id\":1,\"destination_account_id\":2,\"amount\":\"1.000001\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void insufficientFundsReturns422() throws Exception {
        postJson("/accounts", "{\"account_id\":999,\"initial_balance\":\"1.00000\"}")
                .andExpect(status().isCreated());

        postJson("/accounts", "{\"account_id\":1000,\"initial_balance\":\"0.00000\"}")
                .andExpect(status().isCreated());

        postJson("/transactions", "{\"source_account_id\":999,\"destination_account_id\":1000,\"amount\":\"2.00000\"}")
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void transactionWithMissingFieldsReturns400() throws Exception {
        postJson("/transactions", "{\"source_account_id\":1}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void transactionWithZeroAmountReturns400() throws Exception {
        postJson("/transactions", "{\"source_account_id\":1,\"destination_account_id\":2,\"amount\":\"0.00000\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void transactionSourceNotFoundReturns404() throws Exception {
        postJson("/accounts", "{\"account_id\":5001,\"initial_balance\":\"10.00000\"}")
                .andExpect(status().isCreated());

        postJson("/transactions", "{\"source_account_id\":99999,\"destination_account_id\":5001,\"amount\":\"1.00000\"}")
                .andExpect(status().isNotFound());
    }

    @Test
    void transactionDestinationNotFoundReturns404() throws Exception {
        postJson("/accounts", "{\"account_id\":5002,\"initial_balance\":\"10.00000\"}")
                .andExpect(status().isCreated());

        postJson("/transactions", "{\"source_account_id\":5002,\"destination_account_id\":99998,\"amount\":\"1.00000\"}")
                .andExpect(status().isNotFound());
    }

    @Test
    void transferExactFullBalanceSucceeds() throws Exception {
        postJson("/accounts", "{\"account_id\":6001,\"initial_balance\":\"25.00000\"}")
                .andExpect(status().isCreated());

        postJson("/accounts", "{\"account_id\":6002,\"initial_balance\":\"0.00000\"}")
                .andExpect(status().isCreated());

        postJson("/transactions", "{\"source_account_id\":6001,\"destination_account_id\":6002,\"amount\":\"25.00000\"}")
                .andExpect(status().isCreated());

        getJson("/accounts/6001")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("0.00000"));

        getJson("/accounts/6002")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("25.00000"));
    }

    // ── Idempotency ──────────────────────────────────────────────────────
    @Test
    void idempotencyKeyRetriesDoNotDoublePost() throws Exception {
        postJson("/accounts", "{\"account_id\":11,\"initial_balance\":\"50.00000\"}")
                .andExpect(status().isCreated());

        postJson("/accounts", "{\"account_id\":22,\"initial_balance\":\"0.00000\"}")
                .andExpect(status().isCreated());

        String body = "{\"source_account_id\":11,\"destination_account_id\":22,\"amount\":\"10.00000\"}";

        postTransactionWithIdempotencyKey("abc-123", body)
                .andExpect(status().isCreated());

        postTransactionWithIdempotencyKey("abc-123", body)
                .andExpect(status().isCreated());

        getJson("/accounts/11")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("40.00000"));

        getJson("/accounts/22")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("10.00000"));
    }

    @Test
    void idempotencyKeyConflictReturns409() throws Exception {
        postJson("/accounts", "{\"account_id\":33,\"initial_balance\":\"50.00000\"}")
                .andExpect(status().isCreated());

        postJson("/accounts", "{\"account_id\":44,\"initial_balance\":\"0.00000\"}")
                .andExpect(status().isCreated());

        postTransactionWithIdempotencyKey(
                "same-key",
                "{\"source_account_id\":33,\"destination_account_id\":44,\"amount\":\"10.00000\"}")
                .andExpect(status().isCreated());

        postTransactionWithIdempotencyKey(
                "same-key",
                "{\"source_account_id\":33,\"destination_account_id\":44,\"amount\":\"11.00000\"}")
                .andExpect(status().isConflict());
    }

    @Test
    void blankIdempotencyKeyReturns400() throws Exception {
        postTransactionWithIdempotencyKey(
                "   ",
                "{\"source_account_id\":1,\"destination_account_id\":2,\"amount\":\"1.00000\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void tooLongIdempotencyKeyReturns400() throws Exception {
        String longKey = "k".repeat(129);
        postTransactionWithIdempotencyKey(
                longKey,
                "{\"source_account_id\":1,\"destination_account_id\":2,\"amount\":\"1.00000\"}")
                .andExpect(status().isBadRequest());
    }

    // ── Error Response Structure ─────────────────────────────────────────

    @Test
    void errorResponseContainsStructuredBody() throws Exception {
        getJson("/accounts/888888")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.details.account_id").value(888888));
    }

    // ── Data Integrity: Multiple Sequential Transfers ────────────────────

    @Test
    void multipleSequentialTransfersUpdateBalancesCorrectly() throws Exception {
        postJson("/accounts", "{\"account_id\":7001,\"initial_balance\":\"100.00000\"}")
                .andExpect(status().isCreated());

        postJson("/accounts", "{\"account_id\":7002,\"initial_balance\":\"0.00000\"}")
                .andExpect(status().isCreated());

        postJson("/transactions", "{\"source_account_id\":7001,\"destination_account_id\":7002,\"amount\":\"30.00000\"}")
                .andExpect(status().isCreated());

        postJson("/transactions", "{\"source_account_id\":7001,\"destination_account_id\":7002,\"amount\":\"20.00000\"}")
                .andExpect(status().isCreated());

        postJson("/transactions", "{\"source_account_id\":7002,\"destination_account_id\":7001,\"amount\":\"10.00000\"}")
                .andExpect(status().isCreated());

        getJson("/accounts/7001")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("60.00000"));

        getJson("/accounts/7002")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("40.00000"));
    }

    // ── Ledger Verification ──────────────────────────────────────────────

    @Test
    void transferCreatesLedgerEntries() throws Exception {
        postJson("/accounts", "{\"account_id\":8001,\"initial_balance\":\"200.00000\"}")
                .andExpect(status().isCreated());

        postJson("/accounts", "{\"account_id\":8002,\"initial_balance\":\"0.00000\"}")
                .andExpect(status().isCreated());

        postJson("/transactions", "{\"source_account_id\":8001,\"destination_account_id\":8002,\"amount\":\"75.50000\"}")
                .andExpect(status().isCreated());

        List<LedgerEntry> entries8001 = ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(8001);
        assertEquals(1, entries8001.size());
        LedgerEntry debit = entries8001.get(0);
        assertEquals(EntryType.DEBIT, debit.getEntryType());
        assertEquals(new BigDecimal("75.50000"), debit.getAmount());
        assertEquals(new BigDecimal("124.50000"), debit.getBalanceAfter());

        List<LedgerEntry> entries8002 = ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(8002);
        assertEquals(1, entries8002.size());
        LedgerEntry credit = entries8002.get(0);
        assertEquals(EntryType.CREDIT, credit.getEntryType());
        assertEquals(new BigDecimal("75.50000"), credit.getAmount());
        assertEquals(new BigDecimal("75.50000"), credit.getBalanceAfter());

        assertEquals(debit.getTransactionId(), credit.getTransactionId());
    }

    @Test
    void idempotentRetryDoesNotDuplicateLedgerEntries() throws Exception {
        postJson("/accounts", "{\"account_id\":8003,\"initial_balance\":\"100.00000\"}")
                .andExpect(status().isCreated());

        postJson("/accounts", "{\"account_id\":8004,\"initial_balance\":\"0.00000\"}")
                .andExpect(status().isCreated());

        String body = "{\"source_account_id\":8003,\"destination_account_id\":8004,\"amount\":\"10.00000\"}";

        postTransactionWithIdempotencyKey("ledger-idem-1", body)
                .andExpect(status().isCreated());

        postTransactionWithIdempotencyKey("ledger-idem-1", body)
                .andExpect(status().isCreated());

        List<LedgerEntry> entries = ledgerEntryRepository.findByAccountIdOrderByEntryIdAsc(8003);
        assertEquals(1, entries.size());
        assertEquals(EntryType.DEBIT, entries.get(0).getEntryType());
    }

    private ResultActions postJson(String path, String json) throws Exception {
        return mockMvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions getJson(String path) throws Exception {
        return mockMvc.perform(get(path));
    }

    private ResultActions postTransactionWithIdempotencyKey(String key, String json) throws Exception {
        return mockMvc.perform(post("/transactions")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}
