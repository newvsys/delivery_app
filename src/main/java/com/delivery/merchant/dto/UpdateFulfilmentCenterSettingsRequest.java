package com.delivery.merchant.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * Replaces the operational settings of the signed-in fulfilment center. Legal, licence, location and payout
 * details are reviewed during onboarding and cannot be changed here.
 */
public record UpdateFulfilmentCenterSettingsRequest(
        @Schema(example = "QuickMart HSR Layout")
        @NotBlank @Size(max = 150)
        String centerName,

        @Schema(description = "Delivery radius in km (0.5 - 15)", example = "3.0")
        @NotNull @DecimalMin("0.5") @DecimalMax("15.0") @Digits(integer = 2, fraction = 1)
        BigDecimal serviceRadiusKm,

        @Schema(example = "3500")
        @NotNull @Min(100) @Max(500_000)
        Integer storageAreaSqFt,

        @Schema(description = "Cannot be turned off while active CHILLED products exist", example = "true")
        Boolean hasChilledStorage,

        @Schema(description = "Cannot be turned off while active FROZEN products exist", example = "true")
        Boolean hasFrozenStorage,

        @Schema(example = "3")
        @NotNull @Min(1) @Max(60)
        Integer avgDispatchMinutes,

        @Schema(example = "250")
        @Min(1) @Max(100_000)
        Integer maxOrdersPerHour,

        @Schema(description = "Omit both opening and closing time for 24 hours", example = "06:00", type = "string")
        LocalTime openingTime,

        @Schema(description = "May be before openingTime for centers open past midnight", example = "02:00", type = "string")
        LocalTime closingTime) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "openingTime and closingTime must both be given (or both omitted for 24 hours) and must differ")
    public boolean isHoursValid() {
        return MerchantRegistrationRequest.validHours(openingTime, closingTime);
    }
}

