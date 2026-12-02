package com.aspora.transaction.dto;

import com.aspora.transaction.model.TransactionType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

// which account ids are required depends on the type; each handler checks its own
public record TransactionRequest(
        @NotNull TransactionType type,
        String sourceAccountId,
        String destinationAccountId,
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal amount) {
}
