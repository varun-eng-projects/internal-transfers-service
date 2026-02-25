package com.example.internaltransfers.api;

import com.example.internaltransfers.api.dto.SubmitTransactionRequest;
import com.example.internaltransfers.error.InvalidTransferException;
import com.example.internaltransfers.transfers.TransferService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/transactions")
public class TransactionsController {
    private final TransferService transferService;
    private final boolean idempotencyKeyRequired;

    public TransactionsController(
            TransferService transferService,
            @Value("${transfers.idempotency.required:false}") boolean idempotencyKeyRequired) {
        this.transferService = transferService;
        this.idempotencyKeyRequired = idempotencyKeyRequired;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void submit(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody SubmitTransactionRequest request
    ) {
        if (idempotencyKeyRequired && (idempotencyKey == null || idempotencyKey.isBlank())) {
            throw new InvalidTransferException("Idempotency-Key header is required.");
        }
        transferService.submitTransfer(
                request.sourceAccountId(),
                request.destinationAccountId(),
                request.amount(),
                idempotencyKey
        );
    }
}
