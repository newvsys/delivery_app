package com.delivery.merchant.service;

import com.delivery.auth.service.AuthService;
import com.delivery.auth.service.NewAccount;
import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.IdentifierNormalizer;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.service.FleetMapper;
import com.delivery.fleet.service.VerificationRules;
import com.delivery.merchant.dto.MerchantDocumentRequest;
import com.delivery.merchant.dto.MerchantRegistrationRequest;
import com.delivery.merchant.model.MerchantBusiness;
import com.delivery.merchant.model.MerchantDocument;
import com.delivery.merchant.repository.FoodVendorRepository;
import com.delivery.merchant.repository.FulfilmentCenterRepository;
import com.delivery.storage.model.FilePurpose;
import com.delivery.storage.model.StoredFile;
import com.delivery.storage.service.FileStorageService;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import com.delivery.verification.service.PhoneVerificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Onboarding steps shared by food vendors and grocery fulfilment centers: phone verification, licence
 * uniqueness, account creation and mapping of the common business / location / payout details.
 */
@Component
@RequiredArgsConstructor
class MerchantOnboarding {

    static final int MAX_DOCUMENTS = 20;

    private final AuthService authService;
    private final PhoneVerificationService phoneVerificationService;
    private final FoodVendorRepository vendorRepository;
    private final FulfilmentCenterRepository centerRepository;
    private final FileStorageService fileStorageService;

    /**
     * Consumes the phone verification, checks the FSSAI licence is unused and creates the login account.
     * Must run inside the caller's registration transaction.
     */
    User createAccount(MerchantRegistrationRequest request, Role role) {
        phoneVerificationService.consume(request.phoneVerificationId(),
                IdentifierNormalizer.normalizePhone(request.phone()));

        String fssai = request.fssaiLicenceNumber().trim();
        if (vendorRepository.existsByFssaiLicenceNumber(fssai) || centerRepository.existsByFssaiLicenceNumber(fssai)) {
            throw new ApiException(ErrorCode.FSSAI_LICENCE_ALREADY_REGISTERED);
        }

        User user = authService.createAccount(
                new NewAccount(request.fullName(), request.email(), request.phone(), request.password()), role);
        user.setPhoneVerified(true);
        return user;
    }

    /** Copies the common legal, licence, location, hours and payout details onto a new business. */
    void applyCommon(MerchantBusiness business, MerchantRegistrationRequest request, User user) {
        business.setUser(user);
        business.setLegalName(request.legalName().trim());
        business.setBusinessType(request.businessType());
        business.setGstin(FleetMapper.upperOrNull(request.gstin()));
        business.setPan(request.pan().toUpperCase(Locale.ROOT));
        business.setFssaiLicenceNumber(request.fssaiLicenceNumber().trim());
        business.setFssaiLicenceExpiresOn(request.fssaiLicenceExpiresOn());
        business.setAddress(FleetMapper.toAddress(request.address()));
        business.setLatitude(coordinate(request.latitude()));
        business.setLongitude(coordinate(request.longitude()));
        business.setOpeningTime(request.openingTime());
        business.setClosingTime(request.closingTime());
        business.setBankAccount(FleetMapper.toBankAccount(request.bankAccount()));
        business.setAcceptingOrders(false);
        business.setTermsAcceptedAt(Instant.now());
    }

    <D extends MerchantDocument> D fillDocument(D document, MerchantDocumentRequest request, StoredFile file) {
        document.setDocumentType(request.documentType());
        document.setDocumentNumber(FleetMapper.upperOrNull(request.documentNumber()));
        document.setFile(file); // also stores the Cloudinary URL in file_url
        document.setExpiresOn(request.expiresOn());
        return document;
    }

    // ---------------------------------------------------------------- files (Cloudinary)

    /** Claims a document uploaded during registration (tied to the registration's phone verification). */
    StoredFile claimRegistrationDocument(UUID fileId, MerchantRegistrationRequest request, User user) {
        return fileStorageService.claimForRegistration(fileId, FilePurpose.REGISTRATION_DOCUMENT,
                request.phoneVerificationId(), user.getId());
    }

    /** Claims an optional image uploaded during registration; null when no file was given. */
    StoredFile claimRegistrationImage(UUID fileId, FilePurpose purpose, MerchantRegistrationRequest request, User user) {
        if (fileId == null) {
            return null;
        }
        return fileStorageService.claimForRegistration(fileId, purpose, request.phoneVerificationId(), user.getId());
    }

    /** Claims a file uploaded by the signed-in user. */
    StoredFile claimUserFile(UUID fileId, FilePurpose purpose, UUID userId) {
        return fileStorageService.claimForUser(fileId, purpose, userId);
    }

    /** Claims the new image and marks the previous one for deletion from Cloudinary. */
    StoredFile replaceImage(StoredFile current, UUID fileId, FilePurpose purpose, UUID userId) {
        StoredFile replacement = fileStorageService.claimForUser(fileId, purpose, userId);
        fileStorageService.discard(current);
        return replacement;
    }


    /** Only ACTIVE (admin approved) businesses can open for orders; closing is always allowed. */
    void setAcceptingOrders(MerchantBusiness business, boolean acceptingOrders) {
        if (acceptingOrders) {
            VerificationRules.requireActive(business.getVerificationStatus());
        }
        business.setAcceptingOrders(acceptingOrders);
    }

    /** A rejected business that submits a new document goes back to PENDING review. */
    void reopenReviewIfRejected(MerchantBusiness business) {
        business.setVerificationStatus(VerificationRules.afterNewDocument(business.getVerificationStatus()));
    }

    /** Document view with a fresh short-lived signed URL for the (private) file. */
    DocumentResponse toResponse(MerchantDocument d) {
        return DocumentResponse.of(d.getId(), d.getDocumentType().name(), d.getDocumentNumber(), d.getFile(),
                fileStorageService.documentUrl(d.getFile(), d.getFileUrl()), d.getExpiresOn(), d.getStatus(),
                d.getRejectionReason(), d.getVerifiedAt(), d.getCreatedAt());
    }

    private static BigDecimal coordinate(BigDecimal value) {
        return value.setScale(6, RoundingMode.HALF_UP);
    }
}
