package com.aspora.transaction.controller;

import com.aspora.common.RequestHeaders;
import com.aspora.transaction.dto.TransactionRequest;
import com.aspora.transaction.dto.TransactionResponse;
import com.aspora.transaction.model.Transaction;
import com.aspora.transaction.model.TransactionStatus;
import com.aspora.transaction.service.TransactionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    // a rejected transaction is still recorded, so it comes back with its reason and a 422.
    // a retry with the same Idempotency-Key gets the same transaction and status code back.
    @PostMapping
    public ResponseEntity<TransactionResponse> create(@RequestHeader(RequestHeaders.USER_ID) String userId,
                                                      @RequestHeader(RequestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
                                                      @Valid @RequestBody TransactionRequest request) {
        Transaction txn = transactionService.process(userId, idempotencyKey, request);
        HttpStatus status = HttpStatus.UNPROCESSABLE_ENTITY;
        if (txn.getStatus() == TransactionStatus.COMPLETED) {
            status = HttpStatus.CREATED;
        }
        return ResponseEntity.status(status).body(TransactionResponse.from(txn));
    }

    @GetMapping("/{id}")
    public TransactionResponse get(@RequestHeader(RequestHeaders.USER_ID) String userId, @PathVariable String id) {
        return TransactionResponse.from(transactionService.getTransaction(userId, id));
    }

    @GetMapping
    public List<TransactionResponse> listForAccount(@RequestHeader(RequestHeaders.USER_ID) String userId,
                                                    @RequestParam String accountId) {
        List<TransactionResponse> result = new ArrayList<>();
        for (Transaction t : transactionService.getTransactionsForAccount(userId, accountId)) {
            result.add(TransactionResponse.from(t));
        }
        return result;
    }
}
