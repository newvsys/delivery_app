package com.delivery.fleet.dto;

import com.delivery.fleet.model.DeliveryVehicle;
import com.delivery.fleet.model.VehicleType;
import com.delivery.fleet.model.VerificationStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record VehicleResponse(
        UUID id,
        VehicleType vehicleType,
        String registrationNumber,
        String make,
        String model,
        String color,
        LocalDate insuranceExpiresOn,
        boolean active,
        VerificationStatus verificationStatus,
        Instant createdAt) {

    public static VehicleResponse from(DeliveryVehicle v) {
        return new VehicleResponse(v.getId(), v.getVehicleType(), v.getRegistrationNumber(), v.getMake(),
                v.getModel(), v.getColor(), v.getInsuranceExpiresOn(), v.isActive(), v.getVerificationStatus(),
                v.getCreatedAt());
    }
}

