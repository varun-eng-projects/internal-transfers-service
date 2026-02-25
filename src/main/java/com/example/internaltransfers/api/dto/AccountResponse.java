package com.example.internaltransfers.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record AccountResponse(
        @JsonProperty("account_id")
        long accountId,

        @JsonProperty("balance")
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal balance
) {
}

