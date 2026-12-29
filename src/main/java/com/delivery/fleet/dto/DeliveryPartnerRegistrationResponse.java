package com.delivery.fleet.dto;

import com.delivery.auth.dto.AuthResponse;
import com.delivery.user.dto.UserResponse;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/** Same token fields as {@link AuthResponse}, plus the new delivery partner. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DeliveryPartnerRegistrationResponse(
        String accessToken,
        String tokenType,
        @Schema(description = "Access token lifetime in seconds")
        long expiresIn,
        @Schema(description = "Only returned to IOS / ANDROID clients")
        String refreshToken,
        Long refreshExpiresIn,
        UserResponse user,
        DeliveryPartnerResponse partner) {

    public static DeliveryPartnerRegistrationResponse of(AuthResponse auth, DeliveryPartnerResponse partner) {
        return new DeliveryPartnerRegistrationResponse(auth.accessToken(), auth.tokenType(), auth.expiresIn(),
                auth.refreshToken(), auth.refreshExpiresIn(), auth.user(), partner);
    }
}

