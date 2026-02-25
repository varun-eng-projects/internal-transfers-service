package com.example.internaltransfers.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record CreateAccountRequest(
        @JsonProperty("account_id")
        @NotNull
        @Positive
        Long accountId,

        @JsonProperty("initial_balance")
        @NotNull
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        @DecimalMin(value = "0.0", inclusive = true)
        @Digits(integer = 14, fraction = 5)
        BigDecimal initialBalance
) {
}

