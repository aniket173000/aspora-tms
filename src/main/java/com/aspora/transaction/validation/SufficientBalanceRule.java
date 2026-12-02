package com.aspora.transaction.validation;

import com.aspora.account.model.Account;
import com.aspora.common.exception.TransactionRejectedException;
import com.aspora.transaction.model.TransactionContext;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@Order(2)
public class SufficientBalanceRule implements ValidationRule {

    @Override
    public void validate(TransactionContext ctx) {
        Account source = ctx.getSource();
        if (source == null) {
            return; // deposits take nothing out
        }
        BigDecimal amount = ctx.getTransaction().getAmount();
        if (!source.hasAtLeast(amount)) {
            throw new TransactionRejectedException("Insufficient balance in account " + source.getId()
                    + ": available " + source.getBalance() + ", requested " + amount);
        }
    }
}
