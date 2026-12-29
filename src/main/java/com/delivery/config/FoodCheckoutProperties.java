package com.delivery.config;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Food cart / checkout rules bound from {@code app.food.checkout.*} (separate from the grocery rules). The
 * minimum order amount and packaging charge come from the restaurant itself.
 *
 * @param deliveryRadiusKm  restaurants deliver to addresses within this distance
 * @param deliveryFee       delivery fee below {@code freeDeliveryAbove}
 * @param freeDeliveryAbove item total from which delivery is free
 * @param platformFee       flat platform fee per order
 * @param maxCartItems      max distinct dishes (portions) in a cart
 * @param maxQuantityPerItem max units of one dish / portion
 * @param paymentTimeout    online orders not paid within this time are cancelled
 * @param expiryCron        schedule of the job that cancels unpaid orders ({@code -} disables it)
 */
@Validated
@ConfigurationProperties(prefix = "app.food.checkout")
public record FoodCheckoutProperties(
        @DecimalMin("0.5") double deliveryRadiusKm,
        @NotNull @DecimalMin("0.00") BigDecimal deliveryFee,
        @NotNull @DecimalMin("0.00") BigDecimal freeDeliveryAbove,
        @NotNull @DecimalMin("0.00") BigDecimal platformFee,
        @Min(1) @Max(200) int maxCartItems,
        @Min(1) @Max(100) int maxQuantityPerItem,
        @NotNull Duration paymentTimeout,
        @NotBlank String expiryCron) {
}


