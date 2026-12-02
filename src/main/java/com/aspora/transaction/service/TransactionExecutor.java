package com.aspora.transaction.service;

import com.aspora.account.model.Account;
import com.aspora.account.model.LedgerEntry;
import com.aspora.account.repository.AccountRepository;
import com.aspora.account.repository.LedgerRepository;
import com.aspora.common.exception.TransactionRejectedException;
import com.aspora.transaction.handler.TransactionHandler;
import com.aspora.transaction.model.Transaction;
import com.aspora.transaction.model.TransactionContext;
import com.aspora.transaction.repository.TransactionRepository;
import com.aspora.transaction.validation.ValidationRule;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// does the money movement as ONE database transaction:
// lock accounts -> run rules -> debit/credit -> write ledger lines -> mark COMPLETED.
// any exception rolls every one of those writes back together.
// kept as its own class on purpose: @Transactional only works when called from another bean
// (TransactionService), and TransactionService itself must NOT be @Transactional, or the
// PENDING and FAILED writes would roll back along with the money.
@Component
public class TransactionExecutor {

    private final AccountRepository accountRepository;
    private final LedgerRepository ledgerRepository;
    private final TransactionRepository transactionRepository;
    private final List<ValidationRule> rules;

    public TransactionExecutor(AccountRepository accountRepository, LedgerRepository ledgerRepository,
                               TransactionRepository transactionRepository, List<ValidationRule> rules) {
        this.accountRepository = accountRepository;
        this.ledgerRepository = ledgerRepository;
        this.transactionRepository = transactionRepository;
        this.rules = rules;
    }

    @Transactional
    public void execute(Transaction txn, TransactionHandler handler) {
        TransactionContext ctx = lockAccounts(txn);

        for (ValidationRule rule : rules) {
            rule.validate(ctx);
        }

        List<LedgerEntry> entries = handler.apply(ctx);

        if (ctx.getSource() != null) {
            accountRepository.updateBalance(ctx.getSource());
        }
        if (ctx.getDestination() != null) {
            accountRepository.updateBalance(ctx.getDestination());
        }
        for (LedgerEntry e : entries) {
            ledgerRepository.save(e);
        }

        txn.markCompleted();
        if (!transactionRepository.updateStatus(txn)) {
            // the stuck-txn cleanup already failed it; throwing rolls back the money we just moved
            throw new TransactionRejectedException("Transaction " + txn.getId() + " expired before it could complete");
        }
    }

    // always lock in id order, so A->B and B->A running together can't deadlock
    private TransactionContext lockAccounts(Transaction txn) {
        List<String> ids = new ArrayList<>();
        if (txn.getSourceAccountId() != null) {
            ids.add(txn.getSourceAccountId());
        }
        if (txn.getDestinationAccountId() != null) {
            ids.add(txn.getDestinationAccountId());
        }
        Collections.sort(ids);

        Map<String, Account> locked = new HashMap<>();
        for (String id : ids) {
            locked.put(id, accountRepository.lockById(id));
        }
        return new TransactionContext(txn, locked.get(txn.getSourceAccountId()), locked.get(txn.getDestinationAccountId()));
    }
}
