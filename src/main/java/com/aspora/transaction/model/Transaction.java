package com.aspora.transaction.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

public class Transaction {
    private static final int MAX_REASON_LENGTH = 255;

    private final String id;
    private final TransactionType type;
    private final String initiatedBy;
    private final String idempotencyKey;
    private final String sourceAccountId;
    private final String destinationAccountId;
    private final BigDecimal amount;
    private TransactionStatus status;
    private String failureReason;
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Transaction(String id, TransactionType type, String initiatedBy, String idempotencyKey,
                       String sourceAccountId, String destinationAccountId, BigDecimal amount,
                       TransactionStatus status, String failureReason, LocalDateTime createdAt,
                       LocalDateTime updatedAt) {
        this.id = id;
        this.type = type;
        this.initiatedBy = initiatedBy;
        this.idempotencyKey = idempotencyKey;
        this.sourceAccountId = sourceAccountId;
        this.destinationAccountId = destinationAccountId;
        this.amount = amount;
        this.status = status;
        this.failureReason = failureReason;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    // every transaction starts life as PENDING; markCompleted/markFailed move it on from here
    public static Transaction createPending(TransactionType type, String initiatedBy, String idempotencyKey,
                                            String sourceAccountId, String destinationAccountId, BigDecimal amount) {
        LocalDateTime now = LocalDateTime.now();
        return new Transaction(UUID.randomUUID().toString(), type, initiatedBy, idempotencyKey, sourceAccountId,
                destinationAccountId, amount.setScale(2), TransactionStatus.PENDING, null, now, now);
    }

    // true if a retry carries exactly the same payment as this one
    public boolean isSameRequest(TransactionType otherType, String otherSource, String otherDestination,
                                 BigDecimal otherAmount) {
        return type == otherType
                && Objects.equals(sourceAccountId, otherSource)
                && Objects.equals(destinationAccountId, otherDestination)
                && amount.compareTo(otherAmount) == 0;
    }

    public void markCompleted() {
        moveTo(TransactionStatus.COMPLETED);
    }

    public void markFailed(String reason) {
        moveTo(TransactionStatus.FAILED);
        if (reason != null && reason.length() > MAX_REASON_LENGTH) {
            reason = reason.substring(0, MAX_REASON_LENGTH);
        }
        failureReason = reason;
    }

    private void moveTo(TransactionStatus next) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException("Transaction " + id + " cannot move from " + status + " to " + next);
        }
        status = next;
        updatedAt = LocalDateTime.now();
    }

    public String getId() { return id; }
    public TransactionType getType() { return type; }
    public String getInitiatedBy() { return initiatedBy; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getSourceAccountId() { return sourceAccountId; }
    public String getDestinationAccountId() { return destinationAccountId; }
    public BigDecimal getAmount() { return amount; }
    public TransactionStatus getStatus() { return status; }
    public String getFailureReason() { return failureReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
