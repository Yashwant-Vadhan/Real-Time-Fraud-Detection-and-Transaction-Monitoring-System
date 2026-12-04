package com.frauddetection.transaction.dto;

import com.frauddetection.auth.dto.AllowedLocation;
import com.frauddetection.transaction.domain.TransactionType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Request payload for {@code POST /api/v1/customer/transactions} (PRD §5.2).
 */
public record CreateTransactionRequest(
        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
        @DecimalMax(value = "10000000.00", message = "amount must not exceed 10000000.00")
        @Digits(integer = 8, fraction = 2, message = "amount must have at most 2 decimal places")
        BigDecimal amount,

        @NotBlank(message = "merchantName is required")
        @Size(min = 1, max = 120, message = "merchantName must be between 1 and 120 characters")
        @Pattern(regexp = "^[^\\p{Cntrl}]+$", message = "merchantName must not contain control characters")
        String merchantName,

        @NotNull(message = "transactionType is required")
        TransactionType transactionType,

        @NotBlank(message = "location is required")
        @AllowedLocation(message = "location must be one of the allowed locations")
        String location
) {
}
