package com.aspora.transaction.validation;

import com.aspora.transaction.model.TransactionContext;

// every rule bean runs for every transaction; a rule that doesn't apply just returns.
// runs while the accounts are locked, so balances it sees can't change underneath it.
public interface ValidationRule {

    // throws TransactionRejectedException to stop the transaction
    void validate(TransactionContext ctx);
}
