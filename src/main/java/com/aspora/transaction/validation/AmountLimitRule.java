package com.aspora.transaction.validation;

import com.aspora.common.exception.TransactionRejectedException;
import com.aspora.transaction.model.TransactionContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@Order(1)
public class AmountLimitRule implements ValidationRule {

    private final BigDecimal min;
    private final BigDecimal max;

    public AmountLimitRule(@Value("${tms.limit.min}") BigDecimal min, @Value("${tms.limit.max}") BigDecimal max) {
        this.min = min;
        this.max = max;
    }

    @Override
    public void validate(TransactionContext ctx) {
        BigDecimal amount = ctx.getTransaction().getAmount();
        if (amount.compareTo(min) < 0 || amount.compareTo(max) > 0) {
            throw new TransactionRejectedException(
                    "Amount " + amount + " is outside the allowed limit of " + min + " to " + max);
        }
    }
}
