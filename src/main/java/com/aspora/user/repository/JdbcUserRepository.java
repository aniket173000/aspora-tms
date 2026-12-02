package com.aspora.user.repository;

import com.aspora.user.model.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcUserRepository implements UserRepository {

    private static final RowMapper<User> ROW_MAPPER = (rs, i) -> new User(
            rs.getString("id"),
            rs.getString("name"),
            rs.getString("email"),
            rs.getString("phone"),
            rs.getTimestamp("created_at").toLocalDateTime(),
            rs.getTimestamp("updated_at").toLocalDateTime());

    private final JdbcTemplate jdbc;

    public JdbcUserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public User save(User u) {
        jdbc.update("INSERT INTO users (id, name, email, phone, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)",
                u.getId(), u.getName(), u.getEmail(), u.getPhone(),
                Timestamp.valueOf(u.getCreatedAt()), Timestamp.valueOf(u.getUpdatedAt()));
        return u;
    }

    @Override
    public Optional<User> findById(String id) {
        return jdbc.query("SELECT * FROM users WHERE id = ?", ROW_MAPPER, id).stream().findFirst();
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return jdbc.query("SELECT * FROM users WHERE email = ?", ROW_MAPPER, email).stream().findFirst();
    }

    @Override
    public List<User> findAll() {
        return jdbc.query("SELECT * FROM users ORDER BY created_at", ROW_MAPPER);
    }

    @Override
    public User update(User u) {
        jdbc.update("UPDATE users SET name = ?, email = ?, phone = ?, updated_at = ? WHERE id = ?",
                u.getName(), u.getEmail(), u.getPhone(), Timestamp.valueOf(u.getUpdatedAt()), u.getId());
        return u;
    }

    @Override
    public boolean deleteById(String id) {
        return jdbc.update("DELETE FROM users WHERE id = ?", id) > 0;
    }
}
