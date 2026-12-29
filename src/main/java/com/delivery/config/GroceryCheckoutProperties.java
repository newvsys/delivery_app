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
 * Grocery cart / checkout rules bound from {@code app.grocery.checkout.*}.
 *
 * @param minOrderValue     smallest item total that can be checked out
 * @param deliveryFee       delivery fee below {@code freeDeliveryAbove}
 * @param freeDeliveryAbove item total from which delivery is free
 * @param handlingFee       flat packaging / handling fee per order
 * @param maxCartItems      max distinct products in a cart
 * @param paymentTimeout    online orders not paid within this time are cancelled and the stock is released
 * @param expiryCron        schedule of the job that cancels unpaid orders ({@code -} disables it)
 */
@Validated
@ConfigurationProperties(prefix = "app.grocery.checkout")
public record GroceryCheckoutProperties(
        @NotNull @DecimalMin("0.00") BigDecimal minOrderValue,
        @NotNull @DecimalMin("0.00") BigDecimal deliveryFee,
        @NotNull @DecimalMin("0.00") BigDecimal freeDeliveryAbove,
        @NotNull @DecimalMin("0.00") BigDecimal handlingFee,
        @Min(1) @Max(200) int maxCartItems,
        @NotNull Duration paymentTimeout,
        @NotBlank String expiryCron) {
}

