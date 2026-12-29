package com.delivery.fleet.model;

/** Identity, licence and vehicle documents of a delivery person. */
public enum PersonDocumentType {
    /** Only the last 4 digits of the Aadhaar number are stored. */
    AADHAAR,
    PAN_CARD,
    DRIVING_LICENCE,
    VEHICLE_RC,
    VEHICLE_INSURANCE,
    PROFILE_PHOTO,
    POLICE_VERIFICATION,
    OTHER
}

