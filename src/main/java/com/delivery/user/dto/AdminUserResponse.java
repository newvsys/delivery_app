package com.delivery.user.dto;

import com.delivery.user.model.Role;
import com.delivery.user.model.UserStatus;
import com.delivery.user.model.User;

import java.time.Instant;
import java.util.UUID;

/** Admin view of a user (includes account state). */
public record AdminUserResponse(
        UUID id,
        String fullName,
        String email,
        String phone,
        Role role,
        UserStatus status,
        boolean emailVerified,
        boolean phoneVerified,
        Instant lockedUntil,
        Instant lastLoginAt,
        Instant createdAt) {

    public static AdminUserResponse from(User user) {
        return new AdminUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                user.getStatus(),
                user.isEmailVerified(),
                user.isPhoneVerified(),
                user.getLockedUntil(),
                user.getLastLoginAt(),
                user.getCreatedAt());
    }
}

