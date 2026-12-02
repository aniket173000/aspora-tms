package com.aspora.account.controller;

import com.aspora.account.dto.AccountResponse;
import com.aspora.account.dto.LedgerEntryResponse;
import com.aspora.account.model.LedgerEntry;
import com.aspora.account.service.AccountService;
import com.aspora.common.RequestHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse open(@RequestHeader(RequestHeaders.USER_ID) String userId) {
        return AccountResponse.from(accountService.open(userId));
    }

    @GetMapping("/{id}")
    public AccountResponse get(@RequestHeader(RequestHeaders.USER_ID) String userId, @PathVariable String id) {
        return AccountResponse.from(accountService.getOwnedAccount(userId, id));
    }

    @GetMapping("/{id}/ledger")
    public List<LedgerEntryResponse> ledger(@RequestHeader(RequestHeaders.USER_ID) String userId, @PathVariable String id) {
        List<LedgerEntryResponse> result = new ArrayList<>();
        for (LedgerEntry e : accountService.getLedger(userId, id)) {
            result.add(LedgerEntryResponse.from(e));
        }
        return result;
    }
}
