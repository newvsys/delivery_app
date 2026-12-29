package com.delivery.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Step 2 of "forgot password": the OTP received by SMS and the new password. */
public record ResetPasswordRequest(
        @Schema(description = "verificationId returned by /v1/auth/password/forgot")
        @NotNull
        UUID verificationId,
        @Schema(example = "1234")
        @NotBlank
        @Pattern(regexp = "^\\d{4,8}$", message = "must be 4 to 8 digits")
        String otp,
        @Schema(example = "N3w-Passw0rd", minLength = 8, maxLength = 64)
        @NotBlank
        @Size(min = 8, max = 64)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)\\S.*\\S$",
                message = "must contain at least one letter and one digit and must not start or end with whitespace")
        String newPassword) {

    /** Never leak the OTP or password into logs. */
    @Override
    public String toString() {
        return "ResetPasswordRequest[verificationId=" + verificationId + ", otp=***, newPassword=***]";
    }
}

