package com.aspora.transaction.service;

import com.aspora.account.repository.LedgerRepository;
import com.aspora.transaction.dto.CleanupResponse;
import com.aspora.transaction.model.Transaction;
import com.aspora.transaction.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// a row stays PENDING only if the app died between saving it and finishing it.
// money moves in the same commit as COMPLETED, so a stuck PENDING row never moved money:
// failing it is enough, there is nothing to refund.
@Service
public class StuckTransactionCleanupService {

    private static final Logger log = LoggerFactory.getLogger(StuckTransactionCleanupService.class);
    private static final int BATCH_SIZE = 500;

    private final TransactionRepository transactionRepository;
    private final LedgerRepository ledgerRepository;
    private final int timeoutMinutes;

    public StuckTransactionCleanupService(TransactionRepository transactionRepository, LedgerRepository ledgerRepository,
                                          @Value("${tms.pending.timeout-minutes}") int timeoutMinutes) {
        this.transactionRepository = transactionRepository;
        this.ledgerRepository = ledgerRepository;
        this.timeoutMinutes = timeoutMinutes;
    }

    public CleanupResponse expireStuckTransactions() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(timeoutMinutes);
        List<Transaction> stuck = transactionRepository.findPendingCreatedBefore(cutoff, BATCH_SIZE);

        List<String> markedFailed = new ArrayList<>();
        List<String> needsReview = new ArrayList<>();
        for (Transaction txn : stuck) {
            // should never happen: ledger lines on a PENDING row mean money moved without COMPLETED.
            // don't guess at a refund, leave it for a human.
            if (ledgerRepository.countByTransactionId(txn.getId()) > 0) {
                log.error("Transaction {} is PENDING but has ledger entries, needs manual review", txn.getId());
                needsReview.add(txn.getId());
                continue;
            }

            txn.markFailed("Timed out: stuck in PENDING for more than " + timeoutMinutes + " minutes");
            // false = it completed or failed on its own after we read it, so leave it alone
            if (transactionRepository.updateStatus(txn)) {
                log.warn("Transaction {} FAILED by cleanup type={} user={} from={} to={} amount={} createdAt={}",
                        txn.getId(), txn.getType(), txn.getInitiatedBy(), txn.getSourceAccountId(),
                        txn.getDestinationAccountId(), txn.getAmount(), txn.getCreatedAt());
                markedFailed.add(txn.getId());
            }
        }
        return new CleanupResponse(cutoff, stuck.size(), markedFailed, needsReview);
    }
}
