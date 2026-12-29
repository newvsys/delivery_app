package com.delivery.user.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.user.dto.AdminUserResponse;
import com.delivery.user.dto.PageResponse;
import com.delivery.user.dto.UpdateRoleRequest;
import com.delivery.user.dto.UpdateStatusRequest;
import com.delivery.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Admin-only user management. Protected both by the URL rule ({@code /v1/admin/**}) and
 * {@code @PreAuthorize} (defence in depth).
 */
@RestController
@RequestMapping("/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin - Users")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class AdminUserController {

    private final UserService userService;

    @Operation(summary = "List users (paginated)")
    @GetMapping
    public PageResponse<AdminUserResponse> list(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return userService.listUsers(pageable);
    }

    @Operation(summary = "Change a user's role (signs the user out of all sessions)")
    @PatchMapping("/{userId}/role")
    public AdminUserResponse changeRole(@PathVariable UUID userId,
                                        @Valid @RequestBody UpdateRoleRequest request,
                                        @AuthenticationPrincipal Jwt jwt) {
        return userService.changeRole(UUID.fromString(jwt.getSubject()), userId, request.role());
    }

    @Operation(summary = "Enable or disable a user (disabling signs the user out of all sessions)")
    @PatchMapping("/{userId}/status")
    public AdminUserResponse changeStatus(@PathVariable UUID userId,
                                          @Valid @RequestBody UpdateStatusRequest request,
                                          @AuthenticationPrincipal Jwt jwt) {
        return userService.changeStatus(UUID.fromString(jwt.getSubject()), userId, request.status());
    }
}

