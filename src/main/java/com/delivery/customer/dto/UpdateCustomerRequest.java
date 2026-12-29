package com.delivery.customer.dto;

import com.delivery.customer.model.Gender;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Partial update of the signed-in customer's details: only fields that are present (non-null) are changed.
 * Email and phone are not changeable here (they are login identifiers; the phone requires OTP verification).
 */
public record UpdateCustomerRequest(
        @Schema(example = "Priya Sharma")
        @Size(max = 100)
        @Pattern(regexp = ".*\\S.*", message = "must not be blank")
        String fullName,

        @Schema(example = "1995-04-21")
        @Past
        LocalDate dateOfBirth,

        Gender gender,

        @Schema(description = "BCP 47 language tag", example = "hi-IN")
        @Pattern(regexp = "^[a-z]{2}(-[A-Z]{2})?$", message = "must be a language tag like en or hi-IN")
        String preferredLanguage,

        @Schema(description = "Opt in to promotional notifications")
        Boolean marketingOptIn) {
}

