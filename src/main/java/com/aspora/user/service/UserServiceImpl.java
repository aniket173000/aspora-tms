package com.aspora.user.service;

import com.aspora.common.exception.ConflictException;
import com.aspora.common.exception.NotFoundException;
import com.aspora.user.dto.CreateUserRequest;
import com.aspora.user.dto.UpdateUserRequest;
import com.aspora.user.dto.UserResponse;
import com.aspora.user.model.User;
import com.aspora.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    public UserServiceImpl(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    public UserResponse create(CreateUserRequest req) {
        if (userRepository.findByEmail(req.email()).isPresent()) {
            throw new ConflictException("User with email " + req.email() + " already exists");
        }
        LocalDateTime now = LocalDateTime.now();
        User user = new User(UUID.randomUUID().toString(), req.name(), req.email(), req.phone(), now, now);
        return UserResponse.from(userRepository.save(user));
    }

    @Override
    public UserResponse get(String id) {
        return UserResponse.from(findOrThrow(id));
    }

    @Override
    public List<UserResponse> list() {
        List<UserResponse> users = new ArrayList<>();
        for (User u : userRepository.findAll()) {
            users.add(UserResponse.from(u));
        }
        return users;
    }

    @Override
    @Transactional
    public UserResponse update(String id, UpdateUserRequest req) {
        User user = findOrThrow(id);
        if (req.email() != null && !req.email().equals(user.getEmail())) {
            userRepository.findByEmail(req.email()).ifPresent(other -> {
                throw new ConflictException("User with email " + req.email() + " already exists");
            });
            user.setEmail(req.email());
        }
        if (req.name() != null) user.setName(req.name());
        if (req.phone() != null) user.setPhone(req.phone());
        user.setUpdatedAt(LocalDateTime.now());
        return UserResponse.from(userRepository.update(user));
    }

    @Override
    @Transactional
    public void delete(String id) {
        if (!userRepository.deleteById(id)) {
            throw new NotFoundException("User " + id + " not found");
        }
    }

    private User findOrThrow(String id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("User " + id + " not found"));
    }
}
