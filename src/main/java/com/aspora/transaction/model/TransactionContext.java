package com.aspora.transaction.model;

import com.aspora.account.model.Account;

// what rules and handlers work on: the transaction plus its accounts, already row-locked.
// source is null for a deposit, destination is null for a withdrawal.
public class TransactionContext {

    private final Transaction transaction;
    private final Account source;
    private final Account destination;

    public TransactionContext(Transaction transaction, Account source, Account destination) {
        this.transaction = transaction;
        this.source = source;
        this.destination = destination;
    }

    public Transaction getTransaction() { return transaction; }
    public Account getSource() { return source; }
    public Account getDestination() { return destination; }
}
