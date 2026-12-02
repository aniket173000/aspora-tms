package com.aspora.user.service;

import com.aspora.user.dto.CreateUserRequest;
import com.aspora.user.dto.UpdateUserRequest;
import com.aspora.user.dto.UserResponse;

import java.util.List;

public interface UserService {
    UserResponse create(CreateUserRequest request);
    UserResponse get(String id);
    List<UserResponse> list();
    UserResponse update(String id, UpdateUserRequest request);
    void delete(String id);
}
