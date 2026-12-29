package com.delivery.customer.dto;

import com.delivery.auth.dto.AuthResponse;
import com.delivery.user.dto.UserResponse;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/** Same token fields as {@link AuthResponse} (so clients can share handling), plus the customer profile. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CustomerRegistrationResponse(
        String accessToken,
        String tokenType,
        @Schema(description = "Access token lifetime in seconds")
        long expiresIn,
        @Schema(description = "Only returned to IOS / ANDROID clients. Store it in Keychain / Android Keystore-backed storage.")
        String refreshToken,
        @Schema(description = "Refresh token lifetime in seconds (mobile clients only)")
        Long refreshExpiresIn,
        UserResponse user,
        CustomerResponse customer) {

    public static CustomerRegistrationResponse of(AuthResponse auth, CustomerResponse customer) {
        return new CustomerRegistrationResponse(
                auth.accessToken(),
                auth.tokenType(),
                auth.expiresIn(),
                auth.refreshToken(),
                auth.refreshExpiresIn(),
                auth.user(),
                customer);
    }
}

