package com.aspora.account.repository;

import com.aspora.account.model.Account;
import com.aspora.common.exception.NotFoundException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class AccountRepository {

    private static final RowMapper<Account> ROW_MAPPER = (rs, i) -> new Account(
            rs.getString("id"),
            rs.getString("user_id"),
            rs.getBigDecimal("balance"),
            rs.getTimestamp("created_at").toLocalDateTime(),
            rs.getTimestamp("updated_at").toLocalDateTime());

    private final JdbcTemplate jdbc;

    public AccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void save(Account a) {
        jdbc.update("INSERT INTO accounts (id, user_id, balance, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
                a.getId(), a.getUserId(), a.getBalance(),
                Timestamp.valueOf(a.getCreatedAt()), Timestamp.valueOf(a.getUpdatedAt()));
    }

    public Optional<Account> findById(String id) {
        List<Account> rows = jdbc.query("SELECT * FROM accounts WHERE id = ?", ROW_MAPPER, id);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(rows.get(0));
    }

    // row lock held until the surrounding DB transaction ends; other writers to this account wait
    public Account lockById(String id) {
        List<Account> rows = jdbc.query("SELECT * FROM accounts WHERE id = ? FOR UPDATE", ROW_MAPPER, id);
        if (rows.isEmpty()) {
            throw new NotFoundException("Account " + id + " not found");
        }
        return rows.get(0);
    }

    public void updateBalance(Account a) {
        jdbc.update("UPDATE accounts SET balance = ?, updated_at = ? WHERE id = ?",
                a.getBalance(), Timestamp.valueOf(a.getUpdatedAt()), a.getId());
    }
}
