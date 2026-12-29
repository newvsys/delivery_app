package com.delivery.menu.dto;

import com.delivery.fleet.dto.PostalAddressDto;
import com.delivery.merchant.model.FoodPreference;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.merchant.model.FoodVendorType;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Public (customer facing) view of a food vendor outlet; no legal, KYC or payout details. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CatalogVendorResponse(
        UUID id,
        String outletName,
        FoodVendorType vendorType,
        FoodPreference foodPreference,
        List<String> cuisines,
        String logoUrl,
        String coverImageUrl,
        PostalAddressDto address,
        BigDecimal latitude,
        BigDecimal longitude,
        LocalTime openingTime,
        LocalTime closingTime,
        @Schema(description = "Accepting orders and within opening hours right now")
        boolean openNow,
        int avgPreparationMinutes,
        BigDecimal minOrderAmount,
        BigDecimal packagingCharge,
        @Schema(description = "Straight-line distance from the given location (only when a location is given)")
        BigDecimal distanceKm,
        @Schema(description = "Rough delivery time estimate: preparation + travel (only when a location is given)")
        Integer estimatedDeliveryMinutes) {

    public static CatalogVendorResponse from(FoodVendor v, boolean openNow, BigDecimal distanceKm,
                                             Integer estimatedDeliveryMinutes) {
        return new CatalogVendorResponse(v.getId(), v.getOutletName(), v.getVendorType(), v.getFoodPreference(),
                List.copyOf(v.getCuisines()), v.getLogoUrl(), v.getCoverImageUrl(), PostalAddressDto.from(v.getAddress()),
                v.getLatitude(), v.getLongitude(), v.getOpeningTime(), v.getClosingTime(), openNow,
                v.getAvgPreparationMinutes(), v.getMinOrderAmount(), v.getPackagingCharge(), distanceKm,
                estimatedDeliveryMinutes);
    }
}

