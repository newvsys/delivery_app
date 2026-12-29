package com.delivery.fleet.model;

/** Status of a delivery person's association with a delivery partner. */
public enum PartnerPersonStatus {
    /** Requested by the rider, waiting for the partner. */
    PENDING,
    /** Rider works for the partner. A rider has at most one ACTIVE partner. */
    ACTIVE,
    REJECTED,
    /** Ended by the partner or the rider. */
    ENDED
}

