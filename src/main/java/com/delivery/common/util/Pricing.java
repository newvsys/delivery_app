package com.delivery.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Price helpers shared by the food menu and the grocery catalog. */
public final class Pricing {

    private Pricing() {
    }

    /** Whole-number discount of {@code price} against {@code mrp}; null when there is no discount. */
    public static Integer discountPercent(BigDecimal mrp, BigDecimal price) {
        if (mrp == null || price == null || mrp.signum() <= 0 || mrp.compareTo(price) <= 0) {
            return null;
        }
        return mrp.subtract(price).multiply(BigDecimal.valueOf(100)).divide(mrp, 0, RoundingMode.DOWN).intValue();
    }
}

