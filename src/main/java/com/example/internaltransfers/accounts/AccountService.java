package com.example.internaltransfers.accounts;

import com.example.internaltransfers.error.AccountAlreadyExistsException;
import com.example.internaltransfers.error.AccountNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class AccountService {
    private final AccountRepository accountRepository;

    public AccountService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Transactional
    public void createAccount(long accountId, BigDecimal initialBalance) {
        if (accountRepository.existsById(accountId)) {
            throw new AccountAlreadyExistsException(accountId);
        }

        Account account = new Account(accountId, initialBalance);
        try {
            accountRepository.save(account);
        } catch (DataIntegrityViolationException ex) {
            throw new AccountAlreadyExistsException(accountId);
        }
    }

    @Transactional(readOnly = true)
    public Account getAccount(long accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }
}
