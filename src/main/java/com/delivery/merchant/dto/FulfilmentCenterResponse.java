package com.delivery.merchant.dto;

import com.delivery.fleet.dto.BankAccountResponse;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.dto.PostalAddressDto;
import com.delivery.fleet.model.BusinessType;
import com.delivery.fleet.model.VerificationStatus;
import com.delivery.merchant.model.FulfilmentCenter;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Grocery fulfilment center details. Center manager login details are in {@code UserResponse}. */
public record FulfilmentCenterResponse(
        UUID id,
        String centerCode,
        String centerName,
        BigDecimal serviceRadiusKm,
        int storageAreaSqFt,
        boolean hasChilledStorage,
        boolean hasFrozenStorage,
        int avgDispatchMinutes,
        Integer maxOrdersPerHour,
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
        @Schema(description = "Public center photo URL (null if not set)")
        String imageUrl,
        List<DocumentResponse> documents,
        Instant createdAt) {

    public static FulfilmentCenterResponse from(FulfilmentCenter c, String imageUrl, List<DocumentResponse> documents) {
        return new FulfilmentCenterResponse(c.getId(), c.getCenterCode(), c.getCenterName(), c.getServiceRadiusKm(),
                c.getStorageAreaSqFt(), c.isHasChilledStorage(), c.isHasFrozenStorage(), c.getAvgDispatchMinutes(),
                c.getMaxOrdersPerHour(), c.getLegalName(), c.getBusinessType(), c.getGstin(), c.getPan(),
                c.getFssaiLicenceNumber(), c.getFssaiLicenceExpiresOn(), PostalAddressDto.from(c.getAddress()),
                c.getLatitude(), c.getLongitude(), c.getOpeningTime(), c.getClosingTime(),
                BankAccountResponse.from(c.getBankAccount()), c.isAcceptingOrders(), c.getVerificationStatus(),
                c.getVerificationNote(), c.getVerifiedAt(), imageUrl, documents, c.getCreatedAt());
    }
}

