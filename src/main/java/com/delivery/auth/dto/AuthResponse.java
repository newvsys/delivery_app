package com.delivery.auth.dto;

import com.delivery.user.dto.UserResponse;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthResponse(
        String accessToken,
        String tokenType,
        @Schema(description = "Access token lifetime in seconds")
        long expiresIn,
        @Schema(description = "Only returned to IOS / ANDROID clients. Store it in Keychain / Android Keystore-backed storage.")
        String refreshToken,
        @Schema(description = "Refresh token lifetime in seconds (mobile clients only)")
        Long refreshExpiresIn,
        UserResponse user) {
}

