package com.delivery.order.service;

import com.delivery.config.GroceryCheckoutProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Bill of a grocery cart / order: item total + delivery fee (free above a threshold) + handling fee. */
@Component
@RequiredArgsConstructor
public class GroceryPricing {

    private final GroceryCheckoutProperties properties;

    public Bill bill(BigDecimal itemTotal, BigDecimal mrpTotal) {
        BigDecimal items = money(itemTotal);
        BigDecimal mrp = money(mrpTotal.max(itemTotal));
        if (items.signum() == 0) {
            BigDecimal zero = money(BigDecimal.ZERO);
            return new Bill(zero, zero, zero, zero, zero, zero, money(properties.minOrderValue()), zero);
        }
        boolean freeDelivery = items.compareTo(properties.freeDeliveryAbove()) >= 0;
        BigDecimal deliveryFee = freeDelivery ? money(BigDecimal.ZERO) : money(properties.deliveryFee());
        BigDecimal handlingFee = money(properties.handlingFee());
        BigDecimal amountToFreeDelivery = freeDelivery
                ? money(BigDecimal.ZERO) : money(properties.freeDeliveryAbove().subtract(items));
        return new Bill(items, mrp, mrp.subtract(items), deliveryFee, handlingFee,
                items.add(deliveryFee).add(handlingFee), money(properties.minOrderValue()), amountToFreeDelivery);
    }

    public boolean meetsMinimum(BigDecimal itemTotal) {
        return itemTotal.compareTo(properties.minOrderValue()) >= 0;
    }

    public BigDecimal minOrderValue() {
        return money(properties.minOrderValue());
    }

    public static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    /** Customer-facing amount, e.g. "₹26" or "₹26.50". */
    public static String rupees(BigDecimal value) {
        BigDecimal amount = money(value);
        return "₹" + (amount.stripTrailingZeros().scale() <= 0 ? amount.setScale(0, RoundingMode.UNNECESSARY).toPlainString() : amount.toPlainString());
    }

    public record Bill(
            BigDecimal itemTotal,
            @Schema(description = "Sum of MRPs (price when a product has no MRP)")
            BigDecimal mrpTotal,
            @Schema(description = "mrpTotal - itemTotal")
            BigDecimal savings,
            BigDecimal deliveryFee,
            BigDecimal handlingFee,
            @Schema(description = "Amount payable")
            BigDecimal grandTotal,
            BigDecimal minOrderValue,
            @Schema(description = "Items worth this much more get free delivery (0 when delivery is already free)")
            BigDecimal amountToFreeDelivery) {
    }
}

