package com.aspora.user.dto;

import com.aspora.user.model.User;

import java.time.LocalDateTime;

public record UserResponse(
        String id,
        String name,
        String email,
        String phone,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getName(), u.getEmail(), u.getPhone(), u.getCreatedAt(), u.getUpdatedAt());
    }
}
