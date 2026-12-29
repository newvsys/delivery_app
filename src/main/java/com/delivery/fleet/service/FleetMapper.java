package com.delivery.fleet.service;

import com.delivery.fleet.dto.BankAccountRequest;
import com.delivery.fleet.dto.PartnerDocumentRequest;
import com.delivery.fleet.dto.PersonDocumentRequest;
import com.delivery.fleet.dto.PostalAddressDto;
import com.delivery.fleet.dto.VehicleRequest;
import com.delivery.fleet.model.BankAccount;
import com.delivery.fleet.model.DeliveryPartner;
import com.delivery.fleet.model.DeliveryPartnerDocument;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.fleet.model.DeliveryPersonDocument;
import com.delivery.fleet.model.DeliveryVehicle;
import com.delivery.fleet.model.PersonDocumentType;
import com.delivery.fleet.model.PostalAddress;
import com.delivery.storage.model.StoredFile;

import java.util.Locale;

/** Request -> entity conversions with normalization shared by the fleet and merchant services. */
public final class FleetMapper {

    static final String DEFAULT_COUNTRY = "IN";

    private FleetMapper() {
    }

    public static PostalAddress toAddress(PostalAddressDto dto) {
        PostalAddress a = new PostalAddress();
        a.setAddressLine1(dto.addressLine1().trim());
        a.setAddressLine2(trimToNull(dto.addressLine2()));
        a.setCity(dto.city().trim());
        a.setState(dto.state().trim());
        a.setPostalCode(dto.postalCode().trim().toUpperCase(Locale.ROOT));
        a.setCountryCode(dto.countryCode() == null ? DEFAULT_COUNTRY : dto.countryCode().toUpperCase(Locale.ROOT));
        return a;
    }

    public static BankAccount toBankAccount(BankAccountRequest request) {
        if (request == null) {
            return null;
        }
        BankAccount b = new BankAccount();
        b.setAccountHolderName(request.accountHolderName().trim());
        b.setAccountNumber(request.accountNumber());
        b.setIfsc(request.ifsc().toUpperCase(Locale.ROOT));
        return b;
    }

    static DeliveryPartnerDocument toDocument(DeliveryPartner partner, PartnerDocumentRequest request, StoredFile file) {
        DeliveryPartnerDocument d = new DeliveryPartnerDocument();
        d.setPartner(partner);
        d.setDocumentType(request.documentType());
        d.setDocumentNumber(upperOrNull(request.documentNumber()));
        d.setFile(file); // also stores the Cloudinary URL in file_url
        d.setExpiresOn(request.expiresOn());
        return d;
    }

    static DeliveryPersonDocument toDocument(DeliveryPerson person, PersonDocumentRequest request, StoredFile file) {
        DeliveryPersonDocument d = new DeliveryPersonDocument();
        d.setPerson(person);
        d.setDocumentType(request.documentType());
        String number = upperOrNull(request.documentNumber());
        if (number != null && request.documentType() == PersonDocumentType.AADHAAR) {
            // Aadhaar regulations: never store the full number
            number = "XXXXXXXX" + number.substring(number.length() - 4);
        }
        d.setDocumentNumber(number);
        d.setFile(file); // also stores the Cloudinary URL in file_url
        d.setExpiresOn(request.expiresOn());
        return d;
    }

    static DeliveryVehicle toVehicle(DeliveryPerson person, VehicleRequest request) {
        DeliveryVehicle v = new DeliveryVehicle();
        v.setPerson(person);
        v.setVehicleType(request.vehicleType());
        v.setRegistrationNumber(normalizeRegistration(request.registrationNumber()));
        v.setMake(trimToNull(request.make()));
        v.setModel(trimToNull(request.model()));
        v.setColor(trimToNull(request.color()));
        v.setInsuranceExpiresOn(request.insuranceExpiresOn());
        return v;
    }

    /** {@code "ka 01-ab 1234"} -> {@code "KA01AB1234"}; null/blank -> null. */
    static String normalizeRegistration(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    public static String upperOrNull(String value) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : trimmed.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
    }

    public static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
