package com.aspora.common.exception;

// a business rule said no; the transaction is recorded as FAILED with this message
public class TransactionRejectedException extends RuntimeException {
    public TransactionRejectedException(String message) {
        super(message);
    }
}
