package com.ventourkids.features.booking.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record ConfirmContractAmountsRequest(
        @NotNull @DecimalMin(value = "0.01", inclusive = true) BigDecimal confirmedTotalAmount,
        @DecimalMin(value = "0.00", inclusive = true) BigDecimal confirmedDepositAmount,
        String currency) {
}
