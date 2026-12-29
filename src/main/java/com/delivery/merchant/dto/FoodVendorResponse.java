package com.delivery.merchant.dto;

import com.delivery.fleet.dto.BankAccountResponse;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.dto.PostalAddressDto;
import com.delivery.fleet.model.BusinessType;
import com.delivery.fleet.model.VerificationStatus;
import com.delivery.merchant.model.FoodPreference;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.merchant.model.FoodVendorType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Food vendor outlet details. Contact person login details are in {@code UserResponse}. */
public record FoodVendorResponse(
        UUID id,
        String outletName,
        FoodVendorType vendorType,
        FoodPreference foodPreference,
        List<String> cuisines,
        int avgPreparationMinutes,
        BigDecimal minOrderAmount,
        BigDecimal packagingCharge,
        String legalName,
        BusinessType businessType,
        String gstin,
        String pan,
        String fssaiLicenceNumber,
        LocalDate fssaiLicenceExpiresOn,
        PostalAddressDto address,
        BigDecimal latitude,
        BigDecimal longitude,
        LocalTime openingTime,
        LocalTime closingTime,
        BankAccountResponse bankAccount,
        boolean acceptingOrders,
        VerificationStatus verificationStatus,
        String verificationNote,
        Instant verifiedAt,
        @Schema(description = "Public logo URL (null if not set)")
        String logoUrl,
        @Schema(description = "Public cover image URL (null if not set)")
        String coverImageUrl,
        List<DocumentResponse> documents,
        Instant createdAt) {

    public static FoodVendorResponse from(FoodVendor v, String logoUrl, String coverImageUrl,
                                          List<DocumentResponse> documents) {
        return new FoodVendorResponse(v.getId(), v.getOutletName(), v.getVendorType(), v.getFoodPreference(),
                List.copyOf(v.getCuisines()), v.getAvgPreparationMinutes(), v.getMinOrderAmount(), v.getPackagingCharge(),
                v.getLegalName(), v.getBusinessType(), v.getGstin(), v.getPan(), v.getFssaiLicenceNumber(),
                v.getFssaiLicenceExpiresOn(), PostalAddressDto.from(v.getAddress()), v.getLatitude(), v.getLongitude(),
                v.getOpeningTime(), v.getClosingTime(), BankAccountResponse.from(v.getBankAccount()),
                v.isAcceptingOrders(), v.getVerificationStatus(), v.getVerificationNote(), v.getVerifiedAt(),
                logoUrl, coverImageUrl, documents, v.getCreatedAt());
    }
}

