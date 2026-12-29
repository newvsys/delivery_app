package com.delivery.merchant.dto;

import com.delivery.auth.dto.AuthResponse;
import com.delivery.user.dto.UserResponse;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/** Same token fields as {@link AuthResponse}, plus the new food vendor. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FoodVendorRegistrationResponse(
        String accessToken,
        String tokenType,
        @Schema(description = "Access token lifetime in seconds")
        long expiresIn,
        @Schema(description = "Only returned to IOS / ANDROID clients")
        String refreshToken,
        Long refreshExpiresIn,
        UserResponse user,
        FoodVendorResponse vendor) {

    public static FoodVendorRegistrationResponse of(AuthResponse auth, FoodVendorResponse vendor) {
        return new FoodVendorRegistrationResponse(auth.accessToken(), auth.tokenType(), auth.expiresIn(),
                auth.refreshToken(), auth.refreshExpiresIn(), auth.user(), vendor);
    }
}

