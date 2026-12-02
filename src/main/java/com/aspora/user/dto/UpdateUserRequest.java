package com.aspora.user.dto;

import jakarta.validation.constraints.Email;

// All fields optional - only non-null ones are applied.
public record UpdateUserRequest(
        String name,
        @Email String email,
        String phone) {
}
