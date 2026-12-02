package com.aspora.transaction.repository;

import com.aspora.transaction.model.Transaction;
import com.aspora.transaction.model.TransactionStatus;
import com.aspora.transaction.model.TransactionType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class TransactionRepository {

    private static final RowMapper<Transaction> ROW_MAPPER = (rs, i) -> new Transaction(
            rs.getString("id"),
            TransactionType.valueOf(rs.getString("type")),
            rs.getString("initiated_by"),
            rs.getString("idempotency_key"),
            rs.getString("source_account_id"),
            rs.getString("destination_account_id"),
            rs.getBigDecimal("amount"),
            TransactionStatus.valueOf(rs.getString("status")),
            rs.getString("failure_reason"),
            rs.getTimestamp("created_at").toLocalDateTime(),
            rs.getTimestamp("updated_at").toLocalDateTime());

    private final JdbcTemplate jdbc;

    public TransactionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // throws DuplicateKeyException if this user already used the idempotency key
    public void save(Transaction t) {
        jdbc.update("INSERT INTO transactions (id, type, initiated_by, idempotency_key, source_account_id, "
                        + "destination_account_id, amount, status, failure_reason, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                t.getId(), t.getType().name(), t.getInitiatedBy(), t.getIdempotencyKey(), t.getSourceAccountId(),
                t.getDestinationAccountId(), t.getAmount(), t.getStatus().name(), t.getFailureReason(),
                Timestamp.valueOf(t.getCreatedAt()), Timestamp.valueOf(t.getUpdatedAt()));
    }

    public Optional<Transaction> findByIdempotencyKey(String userId, String idempotencyKey) {
        List<Transaction> rows = jdbc.query("SELECT * FROM transactions WHERE initiated_by = ? AND idempotency_key = ?",
                ROW_MAPPER, userId, idempotencyKey);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(rows.get(0));
    }

    // only a PENDING row may change status; the WHERE guards the lifecycle in the DB too.
    // returns false if someone else (the money flow or the stuck-txn cleanup) finished it first.
    public boolean updateStatus(Transaction t) {
        int rows = jdbc.update("UPDATE transactions SET status = ?, failure_reason = ?, updated_at = ? "
                        + "WHERE id = ? AND status = ?",
                t.getStatus().name(), t.getFailureReason(), Timestamp.valueOf(t.getUpdatedAt()),
                t.getId(), TransactionStatus.PENDING.name());
        return rows == 1;
    }

    public List<Transaction> findPendingCreatedBefore(LocalDateTime cutoff, int limit) {
        return jdbc.query("SELECT * FROM transactions WHERE status = ? AND created_at < ? ORDER BY created_at LIMIT ?",
                ROW_MAPPER, TransactionStatus.PENDING.name(), Timestamp.valueOf(cutoff), limit);
    }

    public Optional<Transaction> findById(String id) {
        List<Transaction> rows = jdbc.query("SELECT * FROM transactions WHERE id = ?", ROW_MAPPER, id);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(rows.get(0));
    }

    public List<Transaction> findByAccountId(String accountId) {
        return jdbc.query("SELECT * FROM transactions WHERE source_account_id = ? OR destination_account_id = ? "
                + "ORDER BY created_at, id", ROW_MAPPER, accountId, accountId);
    }
}
