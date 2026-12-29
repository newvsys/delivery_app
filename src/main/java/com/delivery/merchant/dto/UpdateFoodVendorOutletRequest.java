package com.delivery.merchant.dto;

import com.delivery.merchant.model.FoodPreference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

/**
 * Replaces the customer-facing outlet settings of the signed-in food vendor. Legal, licence, location and payout
 * details are reviewed during onboarding and cannot be changed here.
 */
public record UpdateFoodVendorOutletRequest(
        @Schema(example = "Spice Garden - HSR Layout")
        @NotBlank @Size(max = 150)
        String outletName,

        @NotNull
        FoodPreference foodPreference,

        @Schema(example = "[\"North Indian\", \"Biryani\"]")
        @NotEmpty @Size(max = 10)
        List<@NotBlank @Size(max = 40) @Pattern(regexp = "^[^,]+$", message = "must not contain commas") String> cuisines,

        @Schema(example = "20")
        @NotNull @Min(5) @Max(120)
        Integer avgPreparationMinutes,

        @Schema(example = "149.00")
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
        BigDecimal minOrderAmount,

        @Schema(example = "15.00")
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
        BigDecimal packagingCharge,

        @Schema(description = "Omit both opening and closing time for 24 hours", example = "10:00", type = "string")
        LocalTime openingTime,

        @Schema(description = "May be before openingTime for outlets open past midnight", example = "23:00", type = "string")
        LocalTime closingTime) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "openingTime and closingTime must both be given (or both omitted for 24 hours) and must differ")
    public boolean isHoursValid() {
        return MerchantRegistrationRequest.validHours(openingTime, closingTime);
    }
}

