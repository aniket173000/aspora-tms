package com.aspora.account.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

// one line on an account statement; written in the same DB transaction as the balance change
public class LedgerEntry {
    private final String id;
    private final String transactionId;
    private final String accountId;
    private final EntryType entryType;
    private final BigDecimal amount;
    private final BigDecimal balanceAfter;
    private final LocalDateTime createdAt;

    public LedgerEntry(String id, String transactionId, String accountId, EntryType entryType,
                       BigDecimal amount, BigDecimal balanceAfter, LocalDateTime createdAt) {
        this.id = id;
        this.transactionId = transactionId;
        this.accountId = accountId;
        this.entryType = entryType;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.createdAt = createdAt;
    }

    // call these after debit()/credit() so balanceAfter is the new balance
    public static LedgerEntry debit(String transactionId, Account account, BigDecimal amount) {
        return create(transactionId, account, EntryType.DEBIT, amount);
    }

    public static LedgerEntry credit(String transactionId, Account account, BigDecimal amount) {
        return create(transactionId, account, EntryType.CREDIT, amount);
    }

    private static LedgerEntry create(String transactionId, Account account, EntryType type, BigDecimal amount) {
        return new LedgerEntry(UUID.randomUUID().toString(), transactionId, account.getId(), type,
                amount, account.getBalance(), LocalDateTime.now());
    }

    public String getId() { return id; }
    public String getTransactionId() { return transactionId; }
    public String getAccountId() { return accountId; }
    public EntryType getEntryType() { return entryType; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getBalanceAfter() { return balanceAfter; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
