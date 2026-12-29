package com.delivery.merchant.dto;

import com.delivery.common.validation.PhoneNumber;
import com.delivery.fleet.dto.BankAccountRequest;
import com.delivery.fleet.dto.PostalAddressDto;
import com.delivery.fleet.model.BusinessType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Self-registration of a grocery fulfilment center / dark store for instant grocery delivery.
 * The login account is created for the center manager; the phone must be verified via /v1/phone-verification first.
 */
public record FulfilmentCenterRegistrationRequest(
        @Schema(description = "Center manager / contact person", example = "Rahul Verma")
        @NotBlank @Size(max = 100)
        String fullName,

        @Schema(example = "hsr.darkstore@quickmart.in")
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

        // ---------------------------------------------------------------- center

        @Schema(example = "QuickMart HSR Layout")
        @NotBlank @Size(max = 150)
        String centerName,

        @Schema(description = "Delivery radius in km (0.5 - 15)", example = "3.0")
        @NotNull @DecimalMin("0.5") @DecimalMax("15.0") @Digits(integer = 2, fraction = 1)
        BigDecimal serviceRadiusKm,

        @Schema(example = "3500")
        @NotNull @Min(100) @Max(500_000)
        Integer storageAreaSqFt,

        @Schema(description = "Has chilled storage (dairy, fresh produce)", example = "true")
        Boolean hasChilledStorage,

        @Schema(description = "Has frozen storage (ice cream, frozen food)", example = "true")
        Boolean hasFrozenStorage,

        @Schema(description = "Target minutes from order to dispatch (picking + packing)", example = "3")
        @NotNull @Min(1) @Max(60)
        Integer avgDispatchMinutes,

        @Schema(example = "250")
        @Min(1) @Max(100_000)
        Integer maxOrdersPerHour,

        // ---------------------------------------------------------------- legal / licence

        @Schema(example = "QuickMart Retail Pvt Ltd")
        @NotBlank @Size(max = 150)
        String legalName,

        @NotNull
        BusinessType businessType,

        @Schema(description = "GSTIN (required for fulfilment centers)", example = "29ABCDE1234F1Z5")
        @NotBlank
        @Pattern(regexp = "^[0-9]{2}[A-Za-z]{5}[0-9]{4}[A-Za-z][1-9A-Za-z][Zz][0-9A-Za-z]$", message = "must be a valid GSTIN")
        String gstin,

        @Schema(description = "PAN of the business", example = "ABCDE1234F")
        @NotBlank
        @Pattern(regexp = "^[A-Za-z]{5}[0-9]{4}[A-Za-z]$", message = "must be a valid PAN")
        String pan,

        @Schema(description = "FSSAI licence number of this center (storage / retail of food)", example = "11223344556677")
        @NotBlank
        @Pattern(regexp = "^\\d{14}$", message = "must be a 14-digit FSSAI licence number")
        String fssaiLicenceNumber,

        @NotNull @FutureOrPresent
        LocalDate fssaiLicenceExpiresOn,

        // ---------------------------------------------------------------- location / hours

        @NotNull @Valid
        PostalAddressDto address,

        @Schema(example = "12.911600")
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0")
        BigDecimal latitude,

        @Schema(example = "77.638900")
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0")
        BigDecimal longitude,

        @Schema(description = "Omit both opening and closing time for 24 hours", example = "06:00", type = "string")
        LocalTime openingTime,

        @Schema(description = "May be before openingTime for centers open past midnight", example = "02:00", type = "string")
        LocalTime closingTime,

        // ---------------------------------------------------------------- payout / documents

        @Schema(description = "Optional; required before settlements can be paid")
        @Valid
        BankAccountRequest bankAccount,

        @Schema(description = "Optional documents, e.g. FSSAI licence, GST certificate, fire NOC (max 10)")
        @Size(max = 10)
        List<@Valid @NotNull MerchantDocumentRequest> documents,

        @Schema(description = "Optional fileId of a BUSINESS_IMAGE (center photo) uploaded via /v1/uploads/registration")
        UUID imageFileId,

        @Schema(description = "Must be true", example = "true")
        @NotNull @AssertTrue(message = "terms and conditions must be accepted")
        Boolean acceptTerms) implements MerchantRegistrationRequest {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "openingTime and closingTime must both be given (or both omitted for 24 hours) and must differ")
    public boolean isHoursValid() {
        return MerchantRegistrationRequest.validHours(openingTime, closingTime);
    }

    /** Never leak the password into logs. */
    @Override
    public String toString() {
        return "FulfilmentCenterRegistrationRequest[fullName=" + fullName + ", email=" + email + ", phone=" + phone
                + ", centerName=" + centerName + ", password=***]";
    }
}

