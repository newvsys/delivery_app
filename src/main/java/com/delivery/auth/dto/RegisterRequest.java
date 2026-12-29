package com.delivery.auth.dto;

import com.delivery.common.validation.PhoneNumber;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @Schema(example = "Priya Sharma")
        @NotBlank @Size(max = 100)
        String fullName,

        @Schema(example = "priya@example.com")
        @NotBlank @Email @Size(max = 254)
        String email,

        @Schema(description = "Optional mobile number; +91 is added if no country code is given", example = "9876543210")
        @PhoneNumber
        String phone,

        @Schema(example = "S3cure-Passw0rd", minLength = 8, maxLength = 64)
        @NotBlank
        @Size(min = 8, max = 64)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)\\S.*\\S$",
                message = "must contain at least one letter and one digit and must not start or end with whitespace")
        String password) {

    /** Never leak the password into logs. */
    @Override
    public String toString() {
        return "RegisterRequest[fullName=" + fullName + ", email=" + email + ", phone=" + phone + ", password=***]";
    }
}

