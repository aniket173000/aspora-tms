package com.aspora.transaction.controller;

import com.aspora.transaction.dto.CleanupResponse;
import com.aspora.transaction.service.StuckTransactionCleanupService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// ops endpoint; in production this sits behind admin auth or is called by a scheduler
@RestController
@RequestMapping("/api/admin/transactions")
public class TransactionAdminController {

    private final StuckTransactionCleanupService cleanupService;

    public TransactionAdminController(StuckTransactionCleanupService cleanupService) {
        this.cleanupService = cleanupService;
    }

    @PostMapping("/expire-pending")
    public CleanupResponse expirePending() {
        return cleanupService.expireStuckTransactions();
    }
}
