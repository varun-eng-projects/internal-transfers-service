package com.example.internaltransfers.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record SubmitTransactionRequest(
        @JsonProperty("source_account_id")
        @NotNull
        @Positive
        Long sourceAccountId,

        @JsonProperty("destination_account_id")
        @NotNull
        @Positive
        Long destinationAccountId,

        @JsonProperty("amount")
        @NotNull
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        @DecimalMin(value = "0.00001", inclusive = true)
        @Digits(integer = 14, fraction = 5)
        BigDecimal amount
) {
}

