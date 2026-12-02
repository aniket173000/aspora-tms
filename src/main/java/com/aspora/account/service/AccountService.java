package com.aspora.account.service;

import com.aspora.account.model.Account;
import com.aspora.account.model.LedgerEntry;
import com.aspora.account.repository.AccountRepository;
import com.aspora.account.repository.LedgerRepository;
import com.aspora.common.exception.ForbiddenException;
import com.aspora.common.exception.NotFoundException;
import com.aspora.user.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final LedgerRepository ledgerRepository;
    private final UserRepository userRepository;

    public AccountService(AccountRepository accountRepository, LedgerRepository ledgerRepository,
                          UserRepository userRepository) {
        this.accountRepository = accountRepository;
        this.ledgerRepository = ledgerRepository;
        this.userRepository = userRepository;
    }

    public Account open(String userId) {
        if (userRepository.findById(userId).isEmpty()) {
            throw new NotFoundException("User " + userId + " not found");
        }
        Account account = Account.open(userId);
        accountRepository.save(account);
        return account;
    }

    public Account getAccount(String accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new NotFoundException("Account " + accountId + " not found"));
    }

    public Account getOwnedAccount(String userId, String accountId) {
        Account account = getAccount(accountId);
        if (!account.isOwnedBy(userId)) {
            throw new ForbiddenException("Account " + accountId + " does not belong to user " + userId);
        }
        return account;
    }

    public List<LedgerEntry> getLedger(String userId, String accountId) {
        getOwnedAccount(userId, accountId);
        return ledgerRepository.findByAccountId(accountId);
    }
}
