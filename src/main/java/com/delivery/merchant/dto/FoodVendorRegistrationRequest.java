package com.delivery.merchant.dto;

import com.delivery.common.validation.PhoneNumber;
import com.delivery.fleet.dto.BankAccountRequest;
import com.delivery.fleet.dto.PostalAddressDto;
import com.delivery.fleet.model.BusinessType;
import com.delivery.merchant.model.FoodPreference;
import com.delivery.merchant.model.FoodVendorType;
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
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Self-registration of a food vendor outlet (restaurant, cloud kitchen, cafe, ...) for food delivery.
 * The login account is created for the contact person / owner; the phone must be verified via
 * /v1/phone-verification first.
 */
public record FoodVendorRegistrationRequest(
        @Schema(description = "Owner / contact person", example = "Priya Sharma")
        @NotBlank @Size(max = 100)
        String fullName,

        @Schema(example = "orders@spicegarden.in")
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

        // ---------------------------------------------------------------- outlet

        @Schema(description = "Name shown to customers", example = "Spice Garden - HSR Layout")
        @NotBlank @Size(max = 150)
        String outletName,

        @NotNull
        FoodVendorType vendorType,

        @NotNull
        FoodPreference foodPreference,

        @Schema(example = "[\"North Indian\", \"Chinese\", \"Biryani\"]")
        @NotEmpty @Size(max = 10)
        List<@NotBlank @Size(max = 40) @Pattern(regexp = "^[^,]+$", message = "must not contain commas") String> cuisines,

        @Schema(description = "Average time to prepare an order, in minutes", example = "20")
        @NotNull @Min(5) @Max(120)
        Integer avgPreparationMinutes,

        @Schema(example = "149.00")
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
        BigDecimal minOrderAmount,

        @Schema(example = "15.00")
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
        BigDecimal packagingCharge,

        // ---------------------------------------------------------------- legal / licence

        @Schema(example = "Spice Garden Foods Pvt Ltd")
        @NotBlank @Size(max = 150)
        String legalName,

        @NotNull
        BusinessType businessType,

        @Schema(description = "Optional GSTIN", example = "29ABCDE1234F1Z5")
        @Pattern(regexp = "^[0-9]{2}[A-Za-z]{5}[0-9]{4}[A-Za-z][1-9A-Za-z][Zz][0-9A-Za-z]$", message = "must be a valid GSTIN")
        String gstin,

        @Schema(description = "PAN of the business or proprietor", example = "ABCDE1234F")
        @NotBlank
        @Pattern(regexp = "^[A-Za-z]{5}[0-9]{4}[A-Za-z]$", message = "must be a valid PAN")
        String pan,

        @Schema(description = "FSSAI licence / registration number of this outlet", example = "11223344556677")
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

        @Schema(description = "Omit both opening and closing time for 24 hours", example = "10:00", type = "string")
        LocalTime openingTime,

        @Schema(description = "May be before openingTime for outlets open past midnight", example = "23:00", type = "string")
        LocalTime closingTime,

        // ---------------------------------------------------------------- payout / documents

        @Schema(description = "Optional; required before settlements can be paid")
        @Valid
        BankAccountRequest bankAccount,

        @Schema(description = "Optional documents, e.g. FSSAI licence, menu (max 10); more can be added later")
        @Size(max = 10)
        List<@Valid @NotNull MerchantDocumentRequest> documents,

        @Schema(description = "Optional fileId of a BUSINESS_LOGO uploaded via /v1/uploads/registration")
        UUID logoFileId,

        @Schema(description = "Optional fileId of a BUSINESS_IMAGE (cover photo) uploaded via /v1/uploads/registration")
        UUID coverImageFileId,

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
        return "FoodVendorRegistrationRequest[fullName=" + fullName + ", email=" + email + ", phone=" + phone
                + ", outletName=" + outletName + ", vendorType=" + vendorType + ", password=***]";
    }
}

