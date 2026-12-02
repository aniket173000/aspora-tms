package com.aspora;

import com.aspora.common.RequestHeaders;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// thin HTTP client over the real API, so tests read like a sequence of calls
public class TmsApi {

    private final TestRestTemplate http;

    public TmsApi(TestRestTemplate http) {
        this.http = http;
    }

    public String newUser(String name) {
        Map<String, String> body = new HashMap<>();
        body.put("name", name);
        body.put("email", name.toLowerCase() + "-" + UUID.randomUUID() + "@test.com");
        Map res = http.postForObject("/api/users", body, Map.class);
        return (String) res.get("id");
    }

    public String openAccount(String userId) {
        ResponseEntity<Map> res = http.exchange("/api/accounts", HttpMethod.POST, new HttpEntity<>(headers(userId)), Map.class);
        return (String) res.getBody().get("id");
    }

    // opens an account and puts money in through a real DEPOSIT
    public String fundedAccount(String userId, String amount) {
        String accountId = openAccount(userId);
        ResponseEntity<Map> res = deposit(userId, accountId, amount);
        if (res.getStatusCode() != HttpStatus.CREATED) {
            throw new IllegalStateException("funding failed: " + res.getBody());
        }
        return accountId;
    }

    public ResponseEntity<Map> transfer(String userId, String from, String to, String amount) {
        return send(userId, "TRANSFER", from, to, amount);
    }

    public ResponseEntity<Map> deposit(String userId, String to, String amount) {
        return send(userId, "DEPOSIT", null, to, amount);
    }

    public ResponseEntity<Map> withdraw(String userId, String from, String amount) {
        return send(userId, "WITHDRAWAL", from, null, amount);
    }

    // every call is a new logical payment, so it gets a fresh idempotency key
    public ResponseEntity<Map> send(String userId, String type, String from, String to, String amount) {
        return sendWithKey(userId, UUID.randomUUID().toString(), type, from, to, amount);
    }

    // pass the same key twice to simulate a client retry; null sends no key header
    public ResponseEntity<Map> sendWithKey(String userId, String key, String type, String from, String to, String amount) {
        Map<String, Object> body = new HashMap<>();
        body.put("type", type);
        body.put("sourceAccountId", from);
        body.put("destinationAccountId", to);
        body.put("amount", new BigDecimal(amount));
        HttpHeaders h = headers(userId);
        if (key != null) {
            h.set(RequestHeaders.IDEMPOTENCY_KEY, key);
        }
        return http.exchange("/api/transactions", HttpMethod.POST, new HttpEntity<>(body, h), Map.class);
    }

    public ResponseEntity<Map> getAccount(String userId, String accountId) {
        return http.exchange("/api/accounts/" + accountId, HttpMethod.GET, new HttpEntity<>(headers(userId)), Map.class);
    }

    public BigDecimal balance(String userId, String accountId) {
        return new BigDecimal(String.valueOf(getAccount(userId, accountId).getBody().get("balance")));
    }

    public ResponseEntity<List> ledger(String userId, String accountId) {
        return http.exchange("/api/accounts/" + accountId + "/ledger", HttpMethod.GET, new HttpEntity<>(headers(userId)), List.class);
    }

    public ResponseEntity<Map> getTransaction(String userId, String transactionId) {
        return http.exchange("/api/transactions/" + transactionId, HttpMethod.GET, new HttpEntity<>(headers(userId)), Map.class);
    }

    public ResponseEntity<List> transactionsOf(String userId, String accountId) {
        return http.exchange("/api/transactions?accountId=" + accountId, HttpMethod.GET, new HttpEntity<>(headers(userId)), List.class);
    }

    // just the status code, for calls expected to be refused (error bodies aren't lists)
    public HttpStatusCode statusOf(String userId, String path) {
        return http.exchange(path, HttpMethod.GET, new HttpEntity<>(headers(userId)), String.class).getStatusCode();
    }

    private HttpHeaders headers(String userId) {
        HttpHeaders h = new HttpHeaders();
        if (userId != null) {
            h.set(RequestHeaders.USER_ID, userId);
        }
        return h;
    }
}
