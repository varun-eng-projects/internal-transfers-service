package com.example.internaltransfers.api;

import com.example.internaltransfers.accounts.Account;
import com.example.internaltransfers.accounts.AccountService;
import com.example.internaltransfers.api.dto.AccountResponse;
import com.example.internaltransfers.api.dto.CreateAccountRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounts")
public class AccountsController {
    private final AccountService accountService;

    public AccountsController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void createAccount(@Valid @RequestBody CreateAccountRequest request) {
        accountService.createAccount(request.accountId(), request.initialBalance());
    }

    @GetMapping("/{account_id}")
    public AccountResponse getAccount(@PathVariable("account_id") long accountId) {
        Account account = accountService.getAccount(accountId);
        return new AccountResponse(account.getAccountId(), account.getBalance());
    }
}

