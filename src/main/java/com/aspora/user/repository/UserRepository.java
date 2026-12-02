package com.aspora.user.repository;

import com.aspora.user.model.User;

import java.util.List;
import java.util.Optional;

public interface UserRepository {
    User save(User user);
    Optional<User> findById(String id);
    Optional<User> findByEmail(String email);
    List<User> findAll();
    User update(User user);
    boolean deleteById(String id);
}
