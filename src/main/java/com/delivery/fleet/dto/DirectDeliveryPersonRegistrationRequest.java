package com.delivery.fleet.dto;

import com.delivery.common.validation.PhoneNumber;
import com.delivery.customer.model.Gender;
import com.fasterxml.jackson.annotation.JsonIgnore;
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
import java.util.List;
import java.util.UUID;

/**
 * Self-registration of a direct delivery person (rider) who works for the platform without a delivery partner.
 * The phone must be verified via /v1/phone-verification first. A direct rider is paid by the platform, so a
 * vehicle and a bank account are required.
 */
public record DirectDeliveryPersonRegistrationRequest(
        @Schema(example = "Arjun Singh")
        @NotBlank @Size(max = 100)
        String fullName,

        @Schema(example = "arjun@example.com")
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

        @Schema(description = "Rider must be at least 18 years old", example = "1998-06-15")
        @NotNull @Past
        LocalDate dateOfBirth,

        Gender gender,

        @NotNull @Valid
        PostalAddressDto address,

        @Size(max = 100)
        String emergencyContactName,

        @PhoneNumber
        String emergencyContactPhone,

        @Schema(description = "Required: direct riders are paid by the platform")
        @NotNull @Valid
        BankAccountRequest bankAccount,

        @Schema(description = "Required: the vehicle used for deliveries; more can be added later")
        @NotNull @Valid
        VehicleRequest vehicle,

        @Schema(description = "Optional identity / licence documents (max 10); more can be added later")
        @Size(max = 10)
        List<@Valid @NotNull PersonDocumentRequest> documents,

        @Schema(description = "Optional fileId of a PROFILE_PHOTO uploaded via /v1/uploads/registration")
        UUID profilePhotoFileId,

        @Schema(description = "Must be true", example = "true")
        @NotNull @AssertTrue(message = "terms and conditions must be accepted")
        Boolean acceptTerms) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "delivery person must be at least 18 years old")
    public boolean isAdult() {
        return dateOfBirth == null
                || !dateOfBirth.plusYears(DeliveryPersonRegistrationRequest.MINIMUM_AGE).isAfter(LocalDate.now());
    }

    /** Same data as a general rider registration, without a partner code. */
    public DeliveryPersonRegistrationRequest toRegistrationRequest() {
        return new DeliveryPersonRegistrationRequest(fullName, email, phone, phoneVerificationId, password,
                dateOfBirth, gender, address, emergencyContactName, emergencyContactPhone, bankAccount, vehicle,
                documents, profilePhotoFileId, null, acceptTerms);
    }

    /** Never leak the password into logs. */
    @Override
    public String toString() {
        return "DirectDeliveryPersonRegistrationRequest[fullName=" + fullName + ", email=" + email
                + ", phone=" + phone + ", password=***]";
    }
}

