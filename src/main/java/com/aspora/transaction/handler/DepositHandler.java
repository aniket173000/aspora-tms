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

// cash in: money arrives from outside the system, so only the destination is touched
@Component
public class DepositHandler implements TransactionHandler {

    @Override
    public TransactionType type() {
        return TransactionType.DEPOSIT;
    }

    @Override
    public void checkRequest(TransactionRequest request) {
        if (request.destinationAccountId() == null) {
            throw new IllegalArgumentException("DEPOSIT needs destinationAccountId");
        }
        if (request.sourceAccountId() != null) {
            throw new IllegalArgumentException("DEPOSIT must not have a sourceAccountId");
        }
    }

    @Override
    public String accountOwnedByCaller(TransactionRequest request) {
        return request.destinationAccountId();
    }

    @Override
    public List<LedgerEntry> apply(TransactionContext ctx) {
        Account destination = ctx.getDestination();
        BigDecimal amount = ctx.getTransaction().getAmount();

        destination.credit(amount);

        List<LedgerEntry> entries = new ArrayList<>();
        entries.add(LedgerEntry.credit(ctx.getTransaction().getId(), destination, amount));
        return entries;
    }
}
