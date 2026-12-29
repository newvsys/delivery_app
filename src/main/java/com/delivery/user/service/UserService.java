package com.delivery.user.service;

import com.delivery.auth.model.RevokeReason;
import com.delivery.auth.service.RefreshTokenService;
import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.user.dto.AdminUserResponse;
import com.delivery.user.dto.PageResponse;
import com.delivery.user.dto.UserResponse;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import com.delivery.user.model.UserStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.delivery.user.repository.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokenService;

    @Transactional(readOnly = true)
    public UserResponse getProfile(UUID userId) {
        return UserResponse.from(load(userId));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> listUsers(Pageable pageable) {
        return PageResponse.from(userRepository.findAll(pageable).map(AdminUserResponse::from));
    }

    /** Changes a user's role and signs them out everywhere so the new role takes effect on next login. */
    @Transactional
    public AdminUserResponse changeRole(UUID actingAdminId, UUID userId, Role role) {
        preventSelfModification(actingAdminId, userId);
        User user = load(userId);
        if (user.getRole() != role) {
            log.info("Role change: userId={} {} -> {} by adminId={}", userId, user.getRole(), role, actingAdminId);
            user.setRole(role);
            refreshTokenService.revokeAllForUser(userId, RevokeReason.ROLE_CHANGED);
        }
        return AdminUserResponse.from(user);
    }

    /** Enables/disables an account. Disabling revokes all refresh tokens immediately. */
    @Transactional
    public AdminUserResponse changeStatus(UUID actingAdminId, UUID userId, UserStatus status) {
        preventSelfModification(actingAdminId, userId);
        User user = load(userId);
        if (user.getStatus() != status) {
            log.info("Status change: userId={} {} -> {} by adminId={}", userId, user.getStatus(), status, actingAdminId);
            user.setStatus(status);
            if (status == UserStatus.ACTIVE) {
                user.setFailedLoginAttempts(0);
                user.setLockedUntil(null);
            } else {
                refreshTokenService.revokeAllForUser(userId, RevokeReason.ACCOUNT_DISABLED);
            }
        }
        return AdminUserResponse.from(user);
    }

    private User load(UUID userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
    }

    private static void preventSelfModification(UUID actingAdminId, UUID userId) {
        if (actingAdminId.equals(userId)) {
            throw new ApiException(ErrorCode.OPERATION_NOT_ALLOWED, "Administrators cannot change their own role or status.");
        }
    }
}

