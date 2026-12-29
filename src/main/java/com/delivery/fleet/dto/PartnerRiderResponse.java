package com.delivery.fleet.dto;

import com.delivery.fleet.model.AvailabilityStatus;
import com.delivery.fleet.model.DeliveryPartnerPersonMapping;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.fleet.model.PartnerPersonStatus;
import com.delivery.fleet.model.VerificationStatus;

import java.time.Instant;
import java.util.UUID;

/** A rider associated with (or requesting to join) the partner (partner's view). */
public record PartnerRiderResponse(
        UUID associationId,
        PartnerPersonStatus status,
        UUID deliveryPersonId,
        String fullName,
        String phone,
        String city,
        VerificationStatus verificationStatus,
        AvailabilityStatus availabilityStatus,
        Instant joinedAt,
        Instant requestedAt) {

    public static PartnerRiderResponse from(DeliveryPartnerPersonMapping m) {
        DeliveryPerson p = m.getPerson();
        return new PartnerRiderResponse(m.getId(), m.getStatus(), p.getId(), p.getUser().getFullName(),
                p.getUser().getPhone(), p.getAddress().getCity(), p.getVerificationStatus(), p.getAvailabilityStatus(),
                m.getJoinedAt(), m.getCreatedAt());
    }
}

