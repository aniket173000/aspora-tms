package com.aspora.account.dto;

import com.aspora.account.model.EntryType;
import com.aspora.account.model.LedgerEntry;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record LedgerEntryResponse(
        String id,
        String transactionId,
        EntryType entryType,
        BigDecimal amount,
        BigDecimal balanceAfter,
        LocalDateTime createdAt) {

    public static LedgerEntryResponse from(LedgerEntry e) {
        return new LedgerEntryResponse(e.getId(), e.getTransactionId(), e.getEntryType(),
                e.getAmount(), e.getBalanceAfter(), e.getCreatedAt());
    }
}
