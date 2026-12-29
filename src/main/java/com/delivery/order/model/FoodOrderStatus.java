package com.delivery.order.model;

import java.util.Set;

/**
 * Lifecycle of a food order:
 * <pre>
 *   PAYMENT_PENDING --paid--> PLACED --restaurant accepts--> ACCEPTED (preparing) --food ready--> READY
 *       --rider picks up--> OUT_FOR_DELIVERY --rider delivers (customer OTP)--> DELIVERED
 *                                            \--delivery failed--> DELIVERY_FAILED
 * </pre>
 * Online orders start in {@link #PAYMENT_PENDING} and move to {@link #PLACED} once Razorpay confirms the payment;
 * cash on delivery orders start in {@link #PLACED}. A rider can accept the delivery once the restaurant has
 * accepted the order (ACCEPTED / READY). Orders can be {@link #CANCELLED} until pickup.
 */
public enum FoodOrderStatus {
    PAYMENT_PENDING,
    PLACED,
    ACCEPTED,
    READY,
    OUT_FOR_DELIVERY,
    DELIVERED,
    DELIVERY_FAILED,
    CANCELLED;

    private static final Set<FoodOrderStatus> CUSTOMER_CANCELLABLE = Set.of(PAYMENT_PENDING, PLACED);
    private static final Set<FoodOrderStatus> VENDOR_CANCELLABLE = Set.of(PLACED, ACCEPTED, READY);
    /** A rider can take the delivery in these statuses. */
    public static final Set<FoodOrderStatus> DISPATCHABLE = Set.of(ACCEPTED, READY);
    /** Statuses in which an assigned rider is still working on the order. */
    public static final Set<FoodOrderStatus> RIDER_ACTIVE = Set.of(ACCEPTED, READY, OUT_FOR_DELIVERY);
    /** Everything the restaurant sees (unpaid online orders are not sent to the restaurant). */
    public static final Set<FoodOrderStatus> VENDOR_VISIBLE =
            Set.of(PLACED, ACCEPTED, READY, OUT_FOR_DELIVERY, DELIVERED, DELIVERY_FAILED, CANCELLED);

    /** The customer can cancel until the restaurant accepts the order. */
    public boolean isCustomerCancellable() {
        return CUSTOMER_CANCELLABLE.contains(this);
    }

    /** The restaurant can cancel (e.g. dish unavailable) until the rider picks the order up. */
    public boolean isVendorCancellable() {
        return VENDOR_CANCELLABLE.contains(this);
    }

    public boolean isFinished() {
        return this == DELIVERED || this == DELIVERY_FAILED || this == CANCELLED;
    }
}


