package com.aspora.transaction.service;

import com.aspora.account.model.Account;
import com.aspora.account.service.AccountService;
import com.aspora.common.exception.ConflictException;
import com.aspora.common.exception.ForbiddenException;
import com.aspora.common.exception.NotFoundException;
import com.aspora.common.exception.TransactionRejectedException;
import com.aspora.transaction.dto.TransactionRequest;
import com.aspora.transaction.handler.TransactionHandler;
import com.aspora.transaction.handler.TransactionHandlerRegistry;
import com.aspora.transaction.model.Transaction;
import com.aspora.transaction.model.TransactionStatus;
import com.aspora.transaction.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TransactionService {

    private static final Logger log = LoggerFactory.getLogger(TransactionService.class);
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 64;

    private final TransactionHandlerRegistry handlerRegistry;
    private final TransactionExecutor executor;
    private final AccountService accountService;
    private final TransactionRepository transactionRepository;

    public TransactionService(TransactionHandlerRegistry handlerRegistry, TransactionExecutor executor,
                              AccountService accountService, TransactionRepository transactionRepository) {
        this.handlerRegistry = handlerRegistry;
        this.executor = executor;
        this.accountService = accountService;
        this.transactionRepository = transactionRepository;
    }

    public Transaction process(String userId, String idempotencyKey, TransactionRequest request) {
        TransactionHandler handler;
        try {
            handler = validateRequest(userId, idempotencyKey, request);
        } catch (RuntimeException e) {
            // rejected before a record exists, so this log line is the only trace of the attempt
            log.warn("Rejected {} user={} from={} to={} amount={} key={} reason={}", request.type(), userId,
                    request.sourceAccountId(), request.destinationAccountId(), request.amount(), idempotencyKey,
                    e.getMessage());
            throw e;
        }

        Transaction existing = transactionRepository.findByIdempotencyKey(userId, idempotencyKey).orElse(null);
        if (existing != null) {
            return replay(existing, request);
        }

        Transaction txn = Transaction.createPending(request.type(), userId, idempotencyKey,
                request.sourceAccountId(), request.destinationAccountId(), request.amount());
        try {
            // committed on its own, so the record survives even if the money movement rolls back
            transactionRepository.save(txn);
        } catch (DuplicateKeyException e) {
            // a retry with the same key slipped in between our lookup and insert; the unique key picked the winner
            return replay(transactionRepository.findByIdempotencyKey(userId, idempotencyKey).orElseThrow(), request);
        }

        try {
            executor.execute(txn, handler);
        } catch (TransactionRejectedException e) {
            return markFailed(txn, e.getMessage());
        } catch (RuntimeException e) {
            markFailed(txn, "System error: " + e.getMessage());
            throw e;
        }
        log.info("Transaction {} COMPLETED type={} user={} from={} to={} amount={}", txn.getId(), txn.getType(),
                userId, txn.getSourceAccountId(), txn.getDestinationAccountId(), txn.getAmount());
        return txn;
    }

    public Transaction getTransaction(String userId, String transactionId) {
        Transaction txn = findTransaction(transactionId);
        if (isOwner(userId, txn.getSourceAccountId()) || isOwner(userId, txn.getDestinationAccountId())) {
            return txn;
        }
        throw new ForbiddenException("Transaction " + transactionId + " does not involve any account of user " + userId);
    }

    public List<Transaction> getTransactionsForAccount(String userId, String accountId) {
        accountService.getOwnedAccount(userId, accountId);
        return transactionRepository.findByAccountId(accountId);
    }

    private TransactionHandler validateRequest(String userId, String idempotencyKey, TransactionRequest request) {
        checkIdempotencyKey(idempotencyKey);
        TransactionHandler handler = handlerRegistry.get(request.type());
        handler.checkRequest(request);
        checkAccess(userId, handler, request);
        return handler;
    }

    private void checkIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new IllegalArgumentException("Idempotency-Key header must be 1 to " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
    }

    // same key + same payment -> hand back what happened the first time; anything else is a client bug
    private Transaction replay(Transaction existing, TransactionRequest request) {
        if (!existing.isSameRequest(request.type(), request.sourceAccountId(), request.destinationAccountId(),
                request.amount())) {
            throw new ConflictException("Idempotency-Key " + existing.getIdempotencyKey()
                    + " was already used for a different request (transaction " + existing.getId() + ")");
        }
        if (existing.getStatus() == TransactionStatus.PENDING) {
            throw new ConflictException("Transaction " + existing.getId() + " for this Idempotency-Key is still "
                    + "being processed, retry shortly");
        }
        log.info("Replayed transaction {} ({}) for Idempotency-Key {}", existing.getId(), existing.getStatus(),
                existing.getIdempotencyKey());
        return existing;
    }

    private void checkAccess(String userId, TransactionHandler handler, TransactionRequest request) {
        // only the account the money leaves (or a deposit lands in) must be yours; you can send to anyone
        String ownedId = handler.accountOwnedByCaller(request);
        Account owned = accountService.getAccount(ownedId);
        if (!owned.isOwnedBy(userId)) {
            throw new ForbiddenException("Account " + ownedId + " does not belong to user " + userId);
        }
        // the other side of a transfer still has to exist (404)
        String otherId = ownedId.equals(request.sourceAccountId()) ? request.destinationAccountId() : request.sourceAccountId();
        if (otherId != null) {
            accountService.getAccount(otherId);
        }
    }

    private Transaction markFailed(Transaction txn, String reason) {
        // reload: after a rollback the in-memory copy may already say COMPLETED
        Transaction fresh = findTransaction(txn.getId());
        if (fresh.getStatus() != TransactionStatus.PENDING) {
            return fresh; // the stuck-txn cleanup already marked it FAILED
        }
        fresh.markFailed(reason);
        if (!transactionRepository.updateStatus(fresh)) {
            return findTransaction(txn.getId());
        }
        log.warn("Transaction {} FAILED type={} user={} from={} to={} amount={} reason={}", fresh.getId(),
                fresh.getType(), fresh.getInitiatedBy(), fresh.getSourceAccountId(),
                fresh.getDestinationAccountId(), fresh.getAmount(), reason);
        return fresh;
    }

    private Transaction findTransaction(String transactionId) {
        return transactionRepository.findById(transactionId)
                .orElseThrow(() -> new NotFoundException("Transaction " + transactionId + " not found"));
    }

    private boolean isOwner(String userId, String accountId) {
        if (accountId == null) {
            return false;
        }
        return accountService.getAccount(accountId).isOwnedBy(userId);
    }
}
