package com.delivery.fleet.dto;

import com.delivery.customer.model.Gender;
import com.delivery.fleet.model.AvailabilityStatus;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.fleet.model.EngagementType;
import com.delivery.fleet.model.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Delivery person (rider) details. Login details are in {@code UserResponse}. */
public record DeliveryPersonResponse(
        UUID id,
        EngagementType engagementType,
        LocalDate dateOfBirth,
        Gender gender,
        PostalAddressDto address,
        String emergencyContactName,
        String emergencyContactPhone,
        BankAccountResponse bankAccount,
        @Schema(description = "Public profile photo URL (null if not set)")
        String profilePhotoUrl,
        VerificationStatus verificationStatus,
        String verificationNote,
        Instant verifiedAt,
        AvailabilityStatus availabilityStatus,
        BigDecimal rating,
        int totalDeliveries,
        List<VehicleResponse> vehicles,
        List<DocumentResponse> documents,
        List<PartnerAssociationResponse> partners,
        Instant createdAt) {

    public static DeliveryPersonResponse from(DeliveryPerson p, List<VehicleResponse> vehicles,
                                              List<DocumentResponse> documents,
                                              List<PartnerAssociationResponse> partners) {
        return new DeliveryPersonResponse(p.getId(), p.getEngagementType(), p.getDateOfBirth(), p.getGender(),
                PostalAddressDto.from(p.getAddress()), p.getEmergencyContactName(), p.getEmergencyContactPhone(),
                BankAccountResponse.from(p.getBankAccount()),
                p.getProfilePhotoUrl(),
                p.getVerificationStatus(), p.getVerificationNote(),
                p.getVerifiedAt(), p.getAvailabilityStatus(), p.getRating(), p.getTotalDeliveries(),
                vehicles, documents, partners, p.getCreatedAt());
    }
}

