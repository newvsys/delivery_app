package com.delivery.config;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

/**
 * Last-mile delivery rules bound from {@code app.grocery.delivery.*}.
 *
 * @param requestRadiusKm      riders see delivery requests of stores within this distance
 * @param maxActiveDeliveries  orders a rider may carry at the same time (batching)
 * @param riderBaseFee         rider's fee per delivery
 * @param riderFeePerKm        extra rider fee per (started) km from store to customer
 * @param maxOtpAttempts       wrong delivery OTPs allowed per order
 */
@Validated
@ConfigurationProperties(prefix = "app.grocery.delivery")
public record GroceryDeliveryProperties(
        @DecimalMin("0.5") double requestRadiusKm,
        @Min(1) @Max(10) int maxActiveDeliveries,
        @NotNull @DecimalMin("0.00") BigDecimal riderBaseFee,
        @NotNull @DecimalMin("0.00") BigDecimal riderFeePerKm,
        @Min(1) @Max(20) int maxOtpAttempts) {
}

