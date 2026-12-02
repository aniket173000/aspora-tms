package com.aspora.transaction.dto;

import com.aspora.transaction.model.Transaction;
import com.aspora.transaction.model.TransactionStatus;
import com.aspora.transaction.model.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TransactionResponse(
        String id,
        TransactionType type,
        String initiatedBy,
        String idempotencyKey,
        String sourceAccountId,
        String destinationAccountId,
        BigDecimal amount,
        TransactionStatus status,
        String failureReason,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static TransactionResponse from(Transaction t) {
        return new TransactionResponse(t.getId(), t.getType(), t.getInitiatedBy(), t.getIdempotencyKey(),
                t.getSourceAccountId(),
                t.getDestinationAccountId(), t.getAmount(), t.getStatus(), t.getFailureReason(),
                t.getCreatedAt(), t.getUpdatedAt());
    }
}
