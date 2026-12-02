package com.aspora.transaction;

import com.aspora.TmsApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// boots the real app on a random port against MySQL (aspora_test) and drives it over HTTP
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class TransactionApiIntegrationTest {

    @Autowired
    TestRestTemplate http;

    TmsApi api;
    String alice;
    String bob;

    @BeforeEach
    void setUp() {
        api = new TmsApi(http);
        alice = api.newUser("Alice");
        bob = api.newUser("Bob");
    }

    // ---- core flow

    @Test
    void transferMovesMoneyAndWritesDebitAndCreditLines() {
        String a = api.fundedAccount(alice, "500");
        String b = api.openAccount(bob);

        ResponseEntity<Map> res = api.transfer(alice, a, b, "100");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(res.getBody().get("status")).isEqualTo("COMPLETED");
        assertThat(api.balance(alice, a)).isEqualByComparingTo("400");
        assertThat(api.balance(bob, b)).isEqualByComparingTo("100");

        // alice: CREDIT 500 (deposit) then DEBIT 100; bob: CREDIT 100, both tied to the same transaction
        List<Map> aliceLedger = api.ledger(alice, a).getBody();
        List<Map> bobLedger = api.ledger(bob, b).getBody();
        Map debit = aliceLedger.get(1);
        Map credit = bobLedger.get(0);
        assertThat(debit.get("entryType")).isEqualTo("DEBIT");
        assertThat(debit.get("balanceAfter").toString()).isEqualTo("400.0");
        assertThat(credit.get("entryType")).isEqualTo("CREDIT");
        assertThat(credit.get("transactionId")).isEqualTo(debit.get("transactionId"));
        System.out.println("alice ledger: " + aliceLedger);
        System.out.println("bob ledger:   " + bobLedger);
    }

    @Test
    void insufficientBalanceIsRecordedAsFailedAndMovesNothing() {
        String a = api.fundedAccount(alice, "50");
        String b = api.openAccount(bob);

        ResponseEntity<Map> res = api.transfer(alice, a, b, "80");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(res.getBody().get("status")).isEqualTo("FAILED");
        assertThat((String) res.getBody().get("failureReason")).startsWith("Insufficient balance");
        assertThat(api.balance(alice, a)).isEqualByComparingTo("50");
        assertThat(api.balance(bob, b)).isEqualByComparingTo("0");
        assertThat(api.ledger(alice, a).getBody()).hasSize(1); // only the funding deposit
        assertThat(api.ledger(bob, b).getBody()).isEmpty();

        // the failed attempt is stored and can be looked up later
        Map stored = api.getTransaction(alice, (String) res.getBody().get("id")).getBody();
        assertThat(stored.get("status")).isEqualTo("FAILED");
        System.out.println("failed txn: " + stored);
    }

    @Test
    void amountOutsideLimitIsRejected() {
        String a = api.fundedAccount(alice, "100000");
        String b = api.openAccount(bob);

        ResponseEntity<Map> tooBig = api.transfer(alice, a, b, "100000.01");
        ResponseEntity<Map> tooSmall = api.transfer(alice, a, b, "0.50");

        assertThat(tooBig.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat((String) tooBig.getBody().get("failureReason")).contains("outside the allowed limit");
        assertThat(tooSmall.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(api.balance(alice, a)).isEqualByComparingTo("100000");
    }

    @Test
    void depositAndWithdrawalWorkThroughTheSameFlow() {
        String a = api.fundedAccount(alice, "300");

        assertThat(api.withdraw(alice, a, "120").getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(api.balance(alice, a)).isEqualByComparingTo("180");

        ResponseEntity<Map> overdraw = api.withdraw(alice, a, "181");
        assertThat(overdraw.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(api.balance(alice, a)).isEqualByComparingTo("180");

        List<Map> history = api.transactionsOf(alice, a).getBody();
        List<String> seen = new ArrayList<>();
        for (Map t : history) {
            seen.add(t.get("type") + ":" + t.get("status"));
        }
        assertThat(seen).containsExactly("DEPOSIT:COMPLETED", "WITHDRAWAL:COMPLETED", "WITHDRAWAL:FAILED");
    }

    // ---- ownership: you can only move money out of (or into, for deposits) your own account

    @Test
    void cannotSendMoneyOutOfSomeoneElsesAccount() {
        String aliceAcc = api.fundedAccount(alice, "500");
        String bobAcc = api.openAccount(bob);

        ResponseEntity<Map> res = api.transfer(bob, aliceAcc, bobAcc, "100");

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(api.balance(alice, aliceAcc)).isEqualByComparingTo("500");
        assertThat(api.transactionsOf(alice, aliceAcc).getBody()).hasSize(1); // nothing recorded beyond funding
    }

    @Test
    void cannotWithdrawFromOrDepositIntoSomeoneElsesAccount() {
        String aliceAcc = api.fundedAccount(alice, "500");

        assertThat(api.withdraw(bob, aliceAcc, "100").getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(api.deposit(bob, aliceAcc, "100").getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(api.balance(alice, aliceAcc)).isEqualByComparingTo("500");
    }

    @Test
    void cannotReadSomeoneElsesAccountLedgerOrTransactions() {
        String aliceAcc = api.fundedAccount(alice, "500");
        Map funding = (Map) api.transactionsOf(alice, aliceAcc).getBody().get(0);
        String txnId = (String) funding.get("id");

        assertThat(api.statusOf(bob, "/api/accounts/" + aliceAcc)).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(api.statusOf(bob, "/api/accounts/" + aliceAcc + "/ledger")).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(api.statusOf(bob, "/api/transactions?accountId=" + aliceAcc)).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(api.statusOf(bob, "/api/transactions/" + txnId)).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void receiverCanSeeTheTransferTheyGot() {
        String aliceAcc = api.fundedAccount(alice, "500");
        String bobAcc = api.openAccount(bob);
        String txnId = (String) api.transfer(alice, aliceAcc, bobAcc, "10").getBody().get("id");

        assertThat(api.getTransaction(bob, txnId).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    // ---- concurrency

    @Test
    void concurrentTransfersNeverOverdraw() throws Exception {
        String a = api.fundedAccount(alice, "300");
        String b = api.openAccount(bob);

        // 50 parallel transfers of 10 from an account holding 300: exactly 30 may succeed
        ExecutorService pool = Executors.newFixedThreadPool(20);
        List<Future<ResponseEntity<Map>>> results = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            results.add(pool.submit(() -> api.transfer(alice, a, b, "10")));
        }
        int completed = 0;
        int failed = 0;
        for (Future<ResponseEntity<Map>> f : results) {
            HttpStatus status = (HttpStatus) f.get(60, TimeUnit.SECONDS).getStatusCode();
            if (status == HttpStatus.CREATED) {
                completed++;
            } else if (status == HttpStatus.UNPROCESSABLE_ENTITY) {
                failed++;
            }
        }
        pool.shutdown();

        System.out.println("completed=" + completed + " failed=" + failed
                + " alice=" + api.balance(alice, a) + " bob=" + api.balance(bob, b));
        assertThat(completed).isEqualTo(30);
        assertThat(failed).isEqualTo(20);
        assertThat(api.balance(alice, a)).isEqualByComparingTo("0");
        assertThat(api.balance(bob, b)).isEqualByComparingTo("300");
    }

    @Test
    void oppositeTransfersAtTheSameTimeDoNotDeadlock() throws Exception {
        String a = api.fundedAccount(alice, "1000");
        String b = api.fundedAccount(bob, "1000");

        ExecutorService pool = Executors.newFixedThreadPool(20);
        List<Future<ResponseEntity<Map>>> results = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            results.add(pool.submit(() -> api.transfer(alice, a, b, "5")));
            results.add(pool.submit(() -> api.transfer(bob, b, a, "5")));
        }
        int completed = 0;
        for (Future<ResponseEntity<Map>> f : results) {
            if (f.get(60, TimeUnit.SECONDS).getStatusCode() == HttpStatus.CREATED) {
                completed++;
            }
        }
        pool.shutdown();

        System.out.println("completed=" + completed + " alice=" + api.balance(alice, a) + " bob=" + api.balance(bob, b));
        assertThat(completed).isEqualTo(80);
        assertThat(api.balance(alice, a)).isEqualByComparingTo("1000");
        assertThat(api.balance(bob, b)).isEqualByComparingTo("1000");
    }

    // ---- idempotency: a retried request must never move money twice

    @Test
    void retryWithSameKeyReturnsTheOriginalTransaction() {
        String a = api.fundedAccount(alice, "500");
        String b = api.openAccount(bob);

        ResponseEntity<Map> first = api.sendWithKey(alice, "pay-rent-dec", "TRANSFER", a, b, "100");
        ResponseEntity<Map> retry = api.sendWithKey(alice, "pay-rent-dec", "TRANSFER", a, b, "100");

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(retry.getBody().get("id")).isEqualTo(first.getBody().get("id"));
        assertThat(api.balance(alice, a)).isEqualByComparingTo("400"); // debited once, not twice
        assertThat(api.balance(bob, b)).isEqualByComparingTo("100");

        // keys are per user: bob using the same key string is a separate payment
        String bobAcc2 = api.fundedAccount(bob, "50");
        assertThat(api.sendWithKey(bob, "pay-rent-dec", "TRANSFER", bobAcc2, a, "10").getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void sameKeyWithDifferentPaymentIsRejected() {
        String a = api.fundedAccount(alice, "500");
        String b = api.openAccount(bob);
        api.sendWithKey(alice, "order-42", "TRANSFER", a, b, "100");

        ResponseEntity<Map> reused = api.sendWithKey(alice, "order-42", "TRANSFER", a, b, "250");

        assertThat(reused.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat((String) reused.getBody().get("message")).contains("already used for a different request");
        assertThat(api.balance(alice, a)).isEqualByComparingTo("400");
    }

    @Test
    void retryOfAFailedTransactionStaysFailed() {
        String a = api.fundedAccount(alice, "50");
        String b = api.openAccount(bob);
        ResponseEntity<Map> first = api.sendWithKey(alice, "big-one", "TRANSFER", a, b, "80");

        // even after topping up, the same key replays the original outcome; a new attempt needs a new key
        api.deposit(alice, a, "100");
        ResponseEntity<Map> retry = api.sendWithKey(alice, "big-one", "TRANSFER", a, b, "80");

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(retry.getBody().get("id")).isEqualTo(first.getBody().get("id"));
        assertThat(api.balance(alice, a)).isEqualByComparingTo("150");
        assertThat(api.sendWithKey(alice, "big-one-retry", "TRANSFER", a, b, "80").getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void parallelRetriesWithSameKeyMoveMoneyOnce() throws Exception {
        String a = api.fundedAccount(alice, "500");
        String b = api.openAccount(bob);

        // a client hammering "retry" 20 times at once
        ExecutorService pool = Executors.newFixedThreadPool(20);
        List<Future<ResponseEntity<Map>>> results = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            results.add(pool.submit(() -> api.sendWithKey(alice, "double-click", "TRANSFER", a, b, "100")));
        }
        List<Object> ids = new ArrayList<>();
        int created = 0;
        int stillPending = 0;
        for (Future<ResponseEntity<Map>> f : results) {
            ResponseEntity<Map> res = f.get(60, TimeUnit.SECONDS);
            if (res.getStatusCode() == HttpStatus.CREATED) {
                created++;
                ids.add(res.getBody().get("id"));
            } else if (res.getStatusCode() == HttpStatus.CONFLICT) {
                stillPending++; // arrived while the first one was mid-flight
            }
        }
        pool.shutdown();

        System.out.println("created=" + created + " 409-in-progress=" + stillPending + " alice=" + api.balance(alice, a));
        assertThat(created + stillPending).isEqualTo(20);
        assertThat(ids).containsOnly(ids.get(0)); // every success is the same transaction
        assertThat(api.balance(alice, a)).isEqualByComparingTo("400");
        assertThat(api.balance(bob, b)).isEqualByComparingTo("100");
    }

    // ---- bad input: rejected up front, nothing recorded

    @Test
    void invalidRequestsAreRejectedBeforeAnythingIsRecorded() {
        String a = api.fundedAccount(alice, "500");
        String b = api.openAccount(bob);

        assertThat(api.transfer(alice, a, a, "10").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(api.transfer(alice, a, null, "10").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(api.transfer(alice, a, b, "-5").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(api.transfer(alice, a, b, "10.555").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(api.send(alice, "DEPOSIT", b, a, "10").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(api.send(alice, "REFUND", a, b, "10").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(api.transfer(null, a, b, "10").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(api.sendWithKey(alice, null, "TRANSFER", a, b, "10").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(api.sendWithKey(alice, "x".repeat(65), "TRANSFER", a, b, "10").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(api.transfer(alice, a, "no-such-account", "10").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(api.openAccount("no-such-user")).isNull();

        assertThat(api.balance(alice, a)).isEqualByComparingTo("500");
        assertThat(api.transactionsOf(alice, a).getBody()).hasSize(1);
    }
}
