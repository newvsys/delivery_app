package com.delivery.order.model;

import java.util.Set;

/**
 * Lifecycle of a grocery order:
 * <pre>
 *   PAYMENT_PENDING --paid--> PLACED --store accepts--> ACCEPTED --store packs--> PACKED
 *       --rider picks up--> OUT_FOR_DELIVERY --rider delivers (customer OTP)--> DELIVERED
 *                                            \--delivery failed--> DELIVERY_FAILED
 * </pre>
 * Online orders start in {@link #PAYMENT_PENDING} (stock is reserved) and move to {@link #PLACED} once Razorpay
 * confirms the payment; cash on delivery orders start in {@link #PLACED}. A rider can accept the delivery once the
 * store has accepted the order (ACCEPTED / PACKED). Orders can be {@link #CANCELLED} until pickup.
 */
public enum GroceryOrderStatus {
    PAYMENT_PENDING,
    PLACED,
    ACCEPTED,
    PACKED,
    OUT_FOR_DELIVERY,
    DELIVERED,
    DELIVERY_FAILED,
    CANCELLED;

    private static final Set<GroceryOrderStatus> CUSTOMER_CANCELLABLE = Set.of(PAYMENT_PENDING, PLACED);
    private static final Set<GroceryOrderStatus> STORE_CANCELLABLE = Set.of(PLACED, ACCEPTED, PACKED);
    /** A rider can take the delivery in these statuses. */
    public static final Set<GroceryOrderStatus> DISPATCHABLE = Set.of(ACCEPTED, PACKED);
    /** Statuses in which an assigned rider is still working on the order. */
    public static final Set<GroceryOrderStatus> RIDER_ACTIVE = Set.of(ACCEPTED, PACKED, OUT_FOR_DELIVERY);
    /** Everything the store sees (unpaid online orders are not sent to the store). */
    public static final Set<GroceryOrderStatus> STORE_VISIBLE =
            Set.of(PLACED, ACCEPTED, PACKED, OUT_FOR_DELIVERY, DELIVERED, DELIVERY_FAILED, CANCELLED);

    /** The customer can cancel until the store accepts the order. */
    public boolean isCustomerCancellable() {
        return CUSTOMER_CANCELLABLE.contains(this);
    }

    /** The store can cancel (e.g. item damaged) until the rider picks the order up. */
    public boolean isStoreCancellable() {
        return STORE_CANCELLABLE.contains(this);
    }

    public boolean isFinished() {
        return this == DELIVERED || this == DELIVERY_FAILED || this == CANCELLED;
    }
}

