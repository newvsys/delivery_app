package com.delivery.fleet.model;

/** How a delivery person (rider) works with the platform. */
public enum EngagementType {
    /** Works directly for the platform (no delivery partner); paid by the platform. */
    DIRECT,
    /** Works under a delivery partner (company / fleet owner); may join a partner by partner code. */
    PARTNER
}

