package com.delivery.order.model;

public enum CancelledBy {
    CUSTOMER,
    /** Grocery fulfilment center. */
    STORE,
    /** Food vendor (restaurant / cloud kitchen). */
    VENDOR,
    /** e.g. payment not completed in time. */
    SYSTEM,
    /** Platform administrator / support. */
    ADMIN
}

