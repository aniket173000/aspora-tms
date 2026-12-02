package com.aspora.account.dto;

import com.aspora.account.model.Account;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AccountResponse(
        String id,
        String userId,
        BigDecimal balance,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getUserId(), a.getBalance(), a.getCreatedAt(), a.getUpdatedAt());
    }
}
