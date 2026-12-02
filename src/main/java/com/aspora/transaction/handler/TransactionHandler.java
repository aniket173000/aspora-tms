package com.aspora.transaction.handler;

import com.aspora.account.model.LedgerEntry;
import com.aspora.transaction.dto.TransactionRequest;
import com.aspora.transaction.model.TransactionContext;
import com.aspora.transaction.model.TransactionType;

import java.util.List;

// one implementation per transaction type; a new type is a new class, nothing else changes
public interface TransactionHandler {

    TransactionType type();

    // rejects a request that doesn't carry the accounts this type needs
    void checkRequest(TransactionRequest request);

    // the account the caller must own to be allowed to run this transaction
    String accountOwnedByCaller(TransactionRequest request);

    // moves the money on the locked accounts and returns the ledger lines to record
    List<LedgerEntry> apply(TransactionContext ctx);
}
