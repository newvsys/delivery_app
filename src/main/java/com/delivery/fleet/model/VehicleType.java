package com.delivery.fleet.model;

public enum VehicleType {
    BICYCLE(false),
    ELECTRIC_BICYCLE(false),
    SCOOTER(true),
    ELECTRIC_SCOOTER(true),
    MOTORCYCLE(true),
    CAR(true);

    private final boolean motorized;

    VehicleType(boolean motorized) {
        this.motorized = motorized;
    }

    /** Motorized vehicles need a registration number (and the rider a driving licence). */
    public boolean isMotorized() {
        return motorized;
    }
}

