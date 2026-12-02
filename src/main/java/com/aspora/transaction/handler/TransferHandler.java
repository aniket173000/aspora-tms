package com.aspora.transaction.handler;

import com.aspora.account.model.LedgerEntry;
import com.aspora.transaction.dto.TransactionRequest;
import com.aspora.transaction.model.TransactionContext;
import com.aspora.transaction.model.TransactionType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Component
public class TransferHandler implements TransactionHandler {

    @Override
    public TransactionType type() {
        return TransactionType.TRANSFER;
    }

    @Override
    public void checkRequest(TransactionRequest request) {
        if (request.sourceAccountId() == null || request.destinationAccountId() == null) {
            throw new IllegalArgumentException("TRANSFER needs both sourceAccountId and destinationAccountId");
        }
        if (request.sourceAccountId().equals(request.destinationAccountId())) {
            throw new IllegalArgumentException("Cannot transfer to the same account");
        }
    }

    // you can send to anyone, but only from your own account
    @Override
    public String accountOwnedByCaller(TransactionRequest request) {
        return request.sourceAccountId();
    }

    @Override
    public List<LedgerEntry> apply(TransactionContext ctx) {
        String txnId = ctx.getTransaction().getId();
        BigDecimal amount = ctx.getTransaction().getAmount();

        ctx.getSource().debit(amount);
        ctx.getDestination().credit(amount);

        List<LedgerEntry> entries = new ArrayList<>();
        entries.add(LedgerEntry.debit(txnId, ctx.getSource(), amount));
        entries.add(LedgerEntry.credit(txnId, ctx.getDestination(), amount));
        return entries;
    }
}
