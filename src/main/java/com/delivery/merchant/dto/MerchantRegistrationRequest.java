package com.delivery.merchant.dto;

import com.delivery.fleet.dto.BankAccountRequest;
import com.delivery.fleet.dto.PostalAddressDto;
import com.delivery.fleet.model.BusinessType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Fields common to food vendor and fulfilment center registration (account, legal, licence, location, payout). */
public interface MerchantRegistrationRequest {

    String fullName();

    String email();

    String phone();

    UUID phoneVerificationId();

    String password();

    String legalName();

    BusinessType businessType();

    String gstin();

    String pan();

    String fssaiLicenceNumber();

    LocalDate fssaiLicenceExpiresOn();

    PostalAddressDto address();

    BigDecimal latitude();

    BigDecimal longitude();

    LocalTime openingTime();

    LocalTime closingTime();

    BankAccountRequest bankAccount();

    List<MerchantDocumentRequest> documents();

    /** Opening and closing time must both be given (or both omitted = open 24 hours) and must differ. */
    static boolean validHours(LocalTime opening, LocalTime closing) {
        if (opening == null || closing == null) {
            return opening == null && closing == null;
        }
        return !opening.equals(closing);
    }
}

