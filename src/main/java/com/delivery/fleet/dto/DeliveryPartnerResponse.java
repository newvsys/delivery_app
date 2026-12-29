package com.delivery.fleet.dto;

import com.delivery.fleet.model.BusinessType;
import com.delivery.fleet.model.DeliveryPartner;
import com.delivery.fleet.model.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Delivery partner (company) details. Contact person login details are in {@code UserResponse}. */
public record DeliveryPartnerResponse(
        UUID id,
        @Schema(description = "Share this code with riders so they can join this partner")
        String partnerCode,
        String businessName,
        BusinessType businessType,
        String gstin,
        String pan,
        PostalAddressDto address,
        BankAccountResponse bankAccount,
        VerificationStatus verificationStatus,
        String verificationNote,
        Instant verifiedAt,
        List<DocumentResponse> documents,
        Instant createdAt) {

    public static DeliveryPartnerResponse from(DeliveryPartner p, List<DocumentResponse> documents) {
        return new DeliveryPartnerResponse(p.getId(), p.getPartnerCode(), p.getBusinessName(), p.getBusinessType(),
                p.getGstin(), p.getPan(), PostalAddressDto.from(p.getAddress()), BankAccountResponse.from(p.getBankAccount()),
                p.getVerificationStatus(), p.getVerificationNote(), p.getVerifiedAt(), documents, p.getCreatedAt());
    }
}

