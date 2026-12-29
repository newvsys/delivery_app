package com.delivery.fleet.dto;

import com.delivery.fleet.model.DeliveryPartnerPersonMapping;
import com.delivery.fleet.model.PartnerPersonStatus;

import java.time.Instant;
import java.util.UUID;

/** A rider's association with a delivery partner (rider's view). */
public record PartnerAssociationResponse(
        UUID id,
        UUID partnerId,
        String partnerCode,
        String businessName,
        PartnerPersonStatus status,
        Instant joinedAt,
        Instant endedAt,
        Instant createdAt) {

    public static PartnerAssociationResponse from(DeliveryPartnerPersonMapping m) {
        return new PartnerAssociationResponse(m.getId(), m.getPartner().getId(), m.getPartner().getPartnerCode(),
                m.getPartner().getBusinessName(), m.getStatus(), m.getJoinedAt(), m.getEndedAt(), m.getCreatedAt());
    }
}

