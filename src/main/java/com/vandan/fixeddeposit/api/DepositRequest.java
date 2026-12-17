package com.vandan.fixeddeposit.api;

import java.math.BigDecimal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * amount is a BigDecimal on purpose: with a long, Jackson would quietly turn 25000.5 into 25000.
 * The amount rules (whole number, configurable minimum) are checked in {@link DepositRequestValidator}.
 */
public record DepositRequest(
        @NotBlank(message = "is required")
        String customerRef,

        @NotNull(message = "is required")
        @Pattern(regexp = "\\d{9,18}", message = "must be 9 to 18 digits")
        String sourceAccount,

        BigDecimal amount,

        @NotNull(message = "is required")
        @Min(value = 6, message = "must be between 6 and 60")
        @Max(value = 60, message = "must be between 6 and 60")
        Integer tenureMonths) {

    @Override
    public String toString() {
        return "DepositRequest[customerRef=" + customerRef + ", amount=" + amount + ", tenureMonths=" + tenureMonths + "]";
    }
}
