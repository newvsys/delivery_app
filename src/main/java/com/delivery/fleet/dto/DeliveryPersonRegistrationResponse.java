package com.delivery.fleet.dto;

import com.delivery.auth.dto.AuthResponse;
import com.delivery.user.dto.UserResponse;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/** Same token fields as {@link AuthResponse}, plus the new delivery person. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DeliveryPersonRegistrationResponse(
        String accessToken,
        String tokenType,
        @Schema(description = "Access token lifetime in seconds")
        long expiresIn,
        @Schema(description = "Only returned to IOS / ANDROID clients")
        String refreshToken,
        Long refreshExpiresIn,
        UserResponse user,
        DeliveryPersonResponse deliveryPerson) {

    public static DeliveryPersonRegistrationResponse of(AuthResponse auth, DeliveryPersonResponse person) {
        return new DeliveryPersonRegistrationResponse(auth.accessToken(), auth.tokenType(), auth.expiresIn(),
                auth.refreshToken(), auth.refreshExpiresIn(), auth.user(), person);
    }
}

