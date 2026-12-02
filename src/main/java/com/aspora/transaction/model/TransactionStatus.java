package com.aspora.transaction.model;

public enum TransactionStatus {
    PENDING,
    COMPLETED,
    FAILED;

    // COMPLETED and FAILED are final
    public boolean canMoveTo(TransactionStatus next) {
        return this == PENDING && (next == COMPLETED || next == FAILED);
    }
}
