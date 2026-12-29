package com.delivery.customer.dto;

import com.delivery.common.validation.PhoneNumber;
import com.delivery.customer.model.Gender;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public record CustomerRegistrationRequest(
        @Schema(example = "Priya Sharma")
        @NotBlank @Size(max = 100)
        String fullName,

        @Schema(example = "priya@example.com")
        @NotBlank @Email @Size(max = 254)
        String email,

        @Schema(description = "Mobile number (+91 is added if no country code is given); "
                + "must be verified via /v1/customers/phone-verification first",
                example = "9876543210")
        @NotBlank
        @PhoneNumber
        String phone,

        @Schema(description = "verificationId of a successful /v1/customers/phone-verification/verify for this phone")
        @NotNull
        UUID phoneVerificationId,

        @Schema(example = "S3cure-Passw0rd", minLength = 8, maxLength = 64)
        @NotBlank
        @Size(min = 8, max = 64)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)\\S.*\\S$",
                message = "must contain at least one letter and one digit and must not start or end with whitespace")
        String password,

        @Schema(description = "Optional", example = "1995-04-21")
        @Past
        LocalDate dateOfBirth,

        @Schema(description = "Optional")
        Gender gender,

        @Schema(description = "BCP 47 language tag, defaults to en", example = "en")
        @Pattern(regexp = "^[a-z]{2}(-[A-Z]{2})?$", message = "must be a language tag like en or hi-IN")
        String preferredLanguage,

        @Schema(description = "Opt in to promotional notifications, defaults to false")
        Boolean marketingOptIn,

        @Schema(description = "Must be true", example = "true")
        @NotNull @AssertTrue(message = "terms and conditions must be accepted")
        Boolean acceptTerms,

        @Schema(description = "Optional first delivery address; becomes the default address")
        @Valid
        AddressRequest address) {

    /** Never leak the password into logs. */
    @Override
    public String toString() {
        return "CustomerRegistrationRequest[fullName=" + fullName + ", email=" + email + ", phone=" + phone
                + ", phoneVerificationId=" + phoneVerificationId
                + ", password=***, dateOfBirth=" + dateOfBirth + ", gender=" + gender
                + ", preferredLanguage=" + preferredLanguage + ", marketingOptIn=" + marketingOptIn
                + ", acceptTerms=" + acceptTerms + ", address=" + address + "]";
    }
}

