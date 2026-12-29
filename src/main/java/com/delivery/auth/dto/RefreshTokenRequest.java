package com.delivery.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * Body for /refresh and /logout from mobile clients. Web clients send no body;
 * their refresh token travels in the HttpOnly cookie.
 */
public record RefreshTokenRequest(
        @Schema(description = "Required for IOS / ANDROID clients; ignored for WEB (cookie is used)")
        @Size(max = 128)
        String refreshToken) {

    @Override
    public String toString() {
        return "RefreshTokenRequest[refreshToken=***]";
    }
}

