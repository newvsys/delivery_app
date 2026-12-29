package com.delivery.fleet.dto;

import com.delivery.common.validation.PhoneNumber;
import com.delivery.fleet.model.BusinessType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Self-registration of a delivery partner (company / fleet owner). The login account (users) is created for
 * the contact person; the phone must be verified via /v1/phone-verification first.
 */
public record DeliveryPartnerRegistrationRequest(
        @Schema(description = "Contact person", example = "Ravi Kumar")
        @NotBlank @Size(max = 100)
        String fullName,

        @Schema(example = "ops@speedylogistics.in")
        @NotBlank @Email @Size(max = 254)
        String email,

        @Schema(description = "Mobile number; +91 is added if no country code is given", example = "9876543210")
        @NotBlank @PhoneNumber
        String phone,

        @Schema(description = "verificationId of a successful phone OTP verification for this phone")
        @NotNull
        UUID phoneVerificationId,

        @Schema(example = "S3cure-Passw0rd", minLength = 8, maxLength = 64)
        @NotBlank
        @Size(min = 8, max = 64)
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)\\S.*\\S$",
                message = "must contain at least one letter and one digit and must not start or end with whitespace")
        String password,

        @Schema(example = "Speedy Logistics Pvt Ltd")
        @NotBlank @Size(max = 150)
        String businessName,

        @NotNull
        BusinessType businessType,

        @Schema(description = "Optional GSTIN", example = "29ABCDE1234F1Z5")
        @Pattern(regexp = "^[0-9]{2}[A-Za-z]{5}[0-9]{4}[A-Za-z][1-9A-Za-z][Zz][0-9A-Za-z]$", message = "must be a valid GSTIN")
        String gstin,

        @Schema(description = "PAN of the business or proprietor", example = "ABCDE1234F")
        @NotBlank
        @Pattern(regexp = "^[A-Za-z]{5}[0-9]{4}[A-Za-z]$", message = "must be a valid PAN")
        String pan,

        @NotNull @Valid
        PostalAddressDto address,

        @Schema(description = "Optional; required before settlements can be paid")
        @Valid
        BankAccountRequest bankAccount,

        @Schema(description = "Optional business documents (max 10); more can be added later")
        @Size(max = 10)
        List<@Valid @NotNull PartnerDocumentRequest> documents,

        @Schema(description = "Must be true", example = "true")
        @NotNull @AssertTrue(message = "terms and conditions must be accepted")
        Boolean acceptTerms) {

    /** Never leak the password into logs. */
    @Override
    public String toString() {
        return "DeliveryPartnerRegistrationRequest[fullName=" + fullName + ", email=" + email + ", phone=" + phone
                + ", businessName=" + businessName + ", businessType=" + businessType + ", password=***]";
    }
}

