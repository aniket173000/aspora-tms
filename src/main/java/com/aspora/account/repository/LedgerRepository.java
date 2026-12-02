package com.aspora.account.repository;

import com.aspora.account.model.EntryType;
import com.aspora.account.model.LedgerEntry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;

@Repository
public class LedgerRepository {

    private static final RowMapper<LedgerEntry> ROW_MAPPER = (rs, i) -> new LedgerEntry(
            rs.getString("id"),
            rs.getString("transaction_id"),
            rs.getString("account_id"),
            EntryType.valueOf(rs.getString("entry_type")),
            rs.getBigDecimal("amount"),
            rs.getBigDecimal("balance_after"),
            rs.getTimestamp("created_at").toLocalDateTime());

    private final JdbcTemplate jdbc;

    public LedgerRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void save(LedgerEntry e) {
        jdbc.update("INSERT INTO ledger_entries (id, transaction_id, account_id, entry_type, amount, balance_after, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                e.getId(), e.getTransactionId(), e.getAccountId(), e.getEntryType().name(),
                e.getAmount(), e.getBalanceAfter(), Timestamp.valueOf(e.getCreatedAt()));
    }

    public int countByTransactionId(String transactionId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries WHERE transaction_id = ?",
                Integer.class, transactionId);
        return count == null ? 0 : count;
    }

    public List<LedgerEntry> findByAccountId(String accountId) {
        return jdbc.query("SELECT * FROM ledger_entries WHERE account_id = ? ORDER BY created_at, id", ROW_MAPPER, accountId);
    }
}
