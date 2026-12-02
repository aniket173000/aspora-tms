package com.aspora.transaction.handler;

import com.aspora.account.model.Account;
import com.aspora.account.model.LedgerEntry;
import com.aspora.transaction.dto.TransactionRequest;
import com.aspora.transaction.model.TransactionContext;
import com.aspora.transaction.model.TransactionType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

// cash out: money leaves the system, so only the source is touched
@Component
public class WithdrawalHandler implements TransactionHandler {

    @Override
    public TransactionType type() {
        return TransactionType.WITHDRAWAL;
    }

    @Override
    public void checkRequest(TransactionRequest request) {
        if (request.sourceAccountId() == null) {
            throw new IllegalArgumentException("WITHDRAWAL needs sourceAccountId");
        }
        if (request.destinationAccountId() != null) {
            throw new IllegalArgumentException("WITHDRAWAL must not have a destinationAccountId");
        }
    }

    @Override
    public String accountOwnedByCaller(TransactionRequest request) {
        return request.sourceAccountId();
    }

    @Override
    public List<LedgerEntry> apply(TransactionContext ctx) {
        Account source = ctx.getSource();
        BigDecimal amount = ctx.getTransaction().getAmount();

        source.debit(amount);

        List<LedgerEntry> entries = new ArrayList<>();
        entries.add(LedgerEntry.debit(ctx.getTransaction().getId(), source, amount));
        return entries;
    }
}
