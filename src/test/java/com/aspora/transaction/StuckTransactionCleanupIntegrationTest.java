package com.aspora.transaction;

import com.aspora.TmsApi;
import com.aspora.account.model.EntryType;
import com.aspora.account.model.LedgerEntry;
import com.aspora.account.repository.LedgerRepository;
import com.aspora.common.exception.TransactionRejectedException;
import com.aspora.transaction.handler.TransferHandler;
import com.aspora.transaction.model.Transaction;
import com.aspora.transaction.model.TransactionStatus;
import com.aspora.transaction.model.TransactionType;
import com.aspora.transaction.repository.TransactionRepository;
import com.aspora.transaction.service.TransactionExecutor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// a crash between "save PENDING" and "finish" leaves a row PENDING; we write such rows directly to simulate it
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class StuckTransactionCleanupIntegrationTest {

    @Autowired
    TestRestTemplate http;
    @Autowired
    TransactionRepository transactionRepository;
    @Autowired
    LedgerRepository ledgerRepository;
    @Autowired
    TransactionExecutor executor;
    @Autowired
    TransferHandler transferHandler;

    TmsApi api;
    String alice;
    String bob;
    String aliceAcc;
    String bobAcc;

    @BeforeEach
    void setUp() {
        api = new TmsApi(http);
        alice = api.newUser("Alice");
        bob = api.newUser("Bob");
        aliceAcc = api.fundedAccount(alice, "500");
        bobAcc = api.openAccount(bob);
    }

    @Test
    void stuckPendingIsFailedAndNoMoneyMoves() {
        Transaction stuck = pendingTransfer("stuck-key", 10);
        Transaction recent = pendingTransfer("recent-key", 1);

        Map res = expirePending();

        List<String> failed = (List<String>) res.get("markedFailed");
        System.out.println("cleanup: " + res);
        assertThat(failed).contains(stuck.getId());
        assertThat(failed).doesNotContain(recent.getId()); // only 1 minute old, could still be in flight

        Map stored = api.getTransaction(alice, stuck.getId()).getBody();
        assertThat(stored.get("status")).isEqualTo("FAILED");
        assertThat((String) stored.get("failureReason")).startsWith("Timed out");
        assertThat(api.getTransaction(alice, recent.getId()).getBody().get("status")).isEqualTo("PENDING");
        assertThat(api.balance(alice, aliceAcc)).isEqualByComparingTo("500");
        assertThat(api.balance(bob, bobAcc)).isEqualByComparingTo("0");

        // running it again changes nothing for this row
        assertThat((List<String>) expirePending().get("markedFailed")).doesNotContain(stuck.getId());
    }

    @Test
    void clientRetryAfterCleanupGetsTheFailedResultInsteadOf409() {
        pendingTransfer("retry-me", 10);
        ResponseEntity<Map> beforeCleanup = api.sendWithKey(alice, "retry-me", "TRANSFER", aliceAcc, bobAcc, "100");

        expirePending();
        ResponseEntity<Map> afterCleanup = api.sendWithKey(alice, "retry-me", "TRANSFER", aliceAcc, bobAcc, "100");

        assertThat(beforeCleanup.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(afterCleanup.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(afterCleanup.getBody().get("status")).isEqualTo("FAILED");
        assertThat(api.balance(alice, aliceAcc)).isEqualByComparingTo("500");
    }

    @Test
    void slowRequestThatFinishesAfterCleanupMovesNoMoney() {
        Transaction slow = pendingTransfer("slow-key", 10);
        expirePending();

        // the original request wakes up and tries to complete the copy it still holds in memory
        assertThatThrownBy(() -> executor.execute(slow, transferHandler))
                .isInstanceOf(TransactionRejectedException.class)
                .hasMessageContaining("expired");

        assertThat(api.balance(alice, aliceAcc)).isEqualByComparingTo("500");
        assertThat(api.balance(bob, bobAcc)).isEqualByComparingTo("0");
        assertThat(ledgerRepository.countByTransactionId(slow.getId())).isZero();
    }

    @Test
    void pendingRowWithLedgerLinesIsLeftForManualReview() {
        Transaction odd = pendingTransfer("odd-key", 10);
        // impossible through the app; simulates someone editing the DB by hand
        ledgerRepository.save(new LedgerEntry(UUID.randomUUID().toString(), odd.getId(), aliceAcc, EntryType.DEBIT,
                new BigDecimal("100.00"), new BigDecimal("400.00"), LocalDateTime.now()));

        Map res = expirePending();

        assertThat((List<String>) res.get("needsReview")).contains(odd.getId());
        assertThat(api.getTransaction(alice, odd.getId()).getBody().get("status")).isEqualTo("PENDING");
    }

    private Transaction pendingTransfer(String key, int minutesAgo) {
        LocalDateTime createdAt = LocalDateTime.now().minusMinutes(minutesAgo);
        Transaction t = new Transaction(UUID.randomUUID().toString(), TransactionType.TRANSFER, alice, key,
                aliceAcc, bobAcc, new BigDecimal("100.00"), TransactionStatus.PENDING, null, createdAt, createdAt);
        transactionRepository.save(t);
        return t;
    }

    private Map expirePending() {
        ResponseEntity<Map> res = http.postForEntity("/api/admin/transactions/expire-pending", null, Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        return res.getBody();
    }
}
