package com.delivery.user.dto;

import com.delivery.user.model.Role;
import com.delivery.user.model.User;

import java.time.Instant;
import java.util.UUID;

/** Public view of a user. Never contains credentials or security counters. */
public record UserResponse(
        UUID id,
        String fullName,
        String email,
        String phone,
        Role role,
        boolean emailVerified,
        boolean phoneVerified,
        Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                user.isEmailVerified(),
                user.isPhoneVerified(),
                user.getCreatedAt());
    }
}

