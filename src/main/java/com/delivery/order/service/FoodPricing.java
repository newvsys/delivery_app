package com.delivery.order.service;

import com.delivery.config.FoodCheckoutProperties;
import com.delivery.merchant.model.FoodVendor;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Bill of a food cart / order: item total + restaurant packaging charge + delivery fee (free above a threshold)
 * + platform fee. The minimum order amount is set by the restaurant.
 */
@Component
@RequiredArgsConstructor
public class FoodPricing {

    private final FoodCheckoutProperties properties;

    public Bill bill(FoodVendor vendor, BigDecimal itemTotal) {
        BigDecimal items = money(itemTotal);
        BigDecimal minimum = minOrderValue(vendor);
        BigDecimal zero = money(BigDecimal.ZERO);
        if (items.signum() == 0) {
            return new Bill(zero, zero, zero, zero, zero, minimum, zero);
        }
        BigDecimal packaging = vendor.getPackagingCharge() == null ? zero : money(vendor.getPackagingCharge());
        boolean freeDelivery = items.compareTo(properties.freeDeliveryAbove()) >= 0;
        BigDecimal deliveryFee = freeDelivery ? zero : money(properties.deliveryFee());
        BigDecimal platformFee = money(properties.platformFee());
        BigDecimal amountToFreeDelivery = freeDelivery ? zero : money(properties.freeDeliveryAbove().subtract(items));
        return new Bill(items, packaging, deliveryFee, platformFee,
                items.add(packaging).add(deliveryFee).add(platformFee), minimum, amountToFreeDelivery);
    }

    public boolean meetsMinimum(FoodVendor vendor, BigDecimal itemTotal) {
        return itemTotal.compareTo(minOrderValue(vendor)) >= 0;
    }

    public static BigDecimal minOrderValue(FoodVendor vendor) {
        return money(vendor.getMinOrderAmount() == null ? BigDecimal.ZERO : vendor.getMinOrderAmount());
    }

    public static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    public record Bill(
            BigDecimal itemTotal,
            @Schema(description = "Restaurant's packaging charge")
            BigDecimal packagingCharge,
            BigDecimal deliveryFee,
            BigDecimal platformFee,
            @Schema(description = "Amount payable")
            BigDecimal grandTotal,
            @Schema(description = "Restaurant's minimum order amount (item total)")
            BigDecimal minOrderValue,
            @Schema(description = "Items worth this much more get free delivery (0 when delivery is already free)")
            BigDecimal amountToFreeDelivery) {
    }
}


