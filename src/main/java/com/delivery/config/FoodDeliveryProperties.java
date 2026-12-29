package com.delivery.config;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

/**
 * Last-mile delivery rules of food orders bound from {@code app.food.delivery.*}. A rider carrying food never
 * carries grocery orders at the same time (and vice versa).
 *
 * @param requestRadiusKm      riders see food delivery requests of restaurants within this distance
 * @param maxActiveDeliveries  food orders a rider may carry at the same time (1 = every food order on its own)
 * @param riderBaseFee         rider's fee per delivery
 * @param riderFeePerKm        extra rider fee per (started) km from restaurant to customer
 * @param maxOtpAttempts       wrong delivery OTPs allowed per order
 */
@Validated
@ConfigurationProperties(prefix = "app.food.delivery")
public record FoodDeliveryProperties(
        @DecimalMin("0.5") double requestRadiusKm,
        @Min(1) @Max(5) int maxActiveDeliveries,
        @NotNull @DecimalMin("0.00") BigDecimal riderBaseFee,
        @NotNull @DecimalMin("0.00") BigDecimal riderFeePerKm,
        @Min(1) @Max(20) int maxOtpAttempts) {
}


