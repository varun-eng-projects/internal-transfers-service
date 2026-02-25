package com.example.internaltransfers.money;

import com.example.internaltransfers.error.InvalidTransferException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

public final class Money {
    public static final int SCALE = 5;

    private Money() {
    }

    /**
     * Normalizes a monetary value to the standard scale (5 decimal places).
     *
     * @throws InvalidTransferException if the value has more than 5 decimal places
     */
    public static BigDecimal normalize(BigDecimal value) {
        Objects.requireNonNull(value, "value");
        try {
            return value.setScale(SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new InvalidTransferException(
                    "Amount must not exceed " + SCALE + " decimal places.");
        }
    }
}
