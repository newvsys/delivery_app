package com.delivery.merchant.service;

import com.delivery.auth.service.AuthResult;
import com.delivery.auth.service.AuthService;
import com.delivery.auth.service.ClientContext;
import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.merchant.dto.FoodVendorImagesRequest;
import com.delivery.merchant.dto.FoodVendorProfileResponse;
import com.delivery.merchant.dto.FoodVendorRegistrationRequest;
import com.delivery.merchant.dto.FoodVendorResponse;
import com.delivery.merchant.dto.MerchantDocumentRequest;
import com.delivery.merchant.dto.UpdateFoodVendorOutletRequest;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.merchant.model.FoodVendorDocument;
import com.delivery.merchant.repository.FoodVendorDocumentRepository;
import com.delivery.merchant.repository.FoodVendorRepository;
import com.delivery.storage.model.FilePurpose;
import com.delivery.storage.model.StoredFile;
import com.delivery.user.dto.UserResponse;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Food vendor (restaurant / cloud kitchen / ...) registration and self-service. */
@Slf4j
@Service
@RequiredArgsConstructor
public class FoodVendorService {

    private final MerchantOnboarding onboarding;
    private final AuthService authService;
    private final FoodVendorRepository vendorRepository;
    private final FoodVendorDocumentRepository documentRepository;

    public record Registration(AuthResult auth, FoodVendorResponse vendor) {
    }

    /**
     * Creates the login account (role FOOD_VENDOR), the outlet (PENDING, not accepting orders),
     * its documents and images in one transaction, then signs the owner in.
     */
    @Transactional
    public Registration register(FoodVendorRegistrationRequest request, ClientContext client) {
        User user = onboarding.createAccount(request, Role.FOOD_VENDOR);

        FoodVendor vendor = new FoodVendor();
        onboarding.applyCommon(vendor, request, user);
        vendor.setOutletName(request.outletName().trim());
        vendor.setVendorType(request.vendorType());
        vendor.setFoodPreference(request.foodPreference());
        vendor.setCuisines(normalizeCuisines(request.cuisines()));
        vendor.setAvgPreparationMinutes(request.avgPreparationMinutes());
        vendor.setMinOrderAmount(request.minOrderAmount());
        vendor.setPackagingCharge(request.packagingCharge());
        vendor.setLogo(onboarding.claimRegistrationImage(request.logoFileId(), FilePurpose.BUSINESS_LOGO, request, user));
        vendor.setCoverImage(onboarding.claimRegistrationImage(request.coverImageFileId(), FilePurpose.BUSINESS_IMAGE,
                request, user));
        vendor = vendorRepository.saveAndFlush(vendor);

        if (request.documents() != null) {
            for (MerchantDocumentRequest document : request.documents()) {
                StoredFile file = onboarding.claimRegistrationDocument(document.fileId(), request, user);
                documentRepository.save(newDocument(vendor, document, file));
            }
            documentRepository.flush();
        }

        AuthResult auth = authService.signIn(user, client);
        log.info("Food vendor registered: userId={} vendorId={} type={}", user.getId(), vendor.getId(), vendor.getVendorType());
        return new Registration(auth, view(vendor));
    }

    @Transactional(readOnly = true)
    public FoodVendorProfileResponse getMyProfile(UUID userId) {
        return profile(myVendor(userId));
    }

    @Transactional
    public DocumentResponse addDocument(UUID userId, MerchantDocumentRequest request) {
        FoodVendor vendor = myVendor(userId);
        if (documentRepository.countByVendorId(vendor.getId()) >= MerchantOnboarding.MAX_DOCUMENTS) {
            throw new ApiException(ErrorCode.LIMIT_REACHED,
                    "At most " + MerchantOnboarding.MAX_DOCUMENTS + " documents can be uploaded.");
        }
        StoredFile file = onboarding.claimUserFile(request.fileId(), FilePurpose.REGISTRATION_DOCUMENT, userId);
        FoodVendorDocument document = documentRepository.saveAndFlush(newDocument(vendor, request, file));
        onboarding.reopenReviewIfRejected(vendor);
        log.info("Food vendor document added: vendorId={} documentId={} type={}",
                vendor.getId(), document.getId(), document.getDocumentType());
        return onboarding.toResponse(document);
    }

    /** Sets / replaces the logo and / or cover image (uploaded via POST /v1/uploads). */
    @Transactional
    public FoodVendorProfileResponse updateImages(UUID userId, FoodVendorImagesRequest request) {
        FoodVendor vendor = myVendor(userId);
        if (request.logoFileId() != null) {
            vendor.setLogo(onboarding.replaceImage(vendor.getLogo(), request.logoFileId(), FilePurpose.BUSINESS_LOGO, userId));
        }
        if (request.coverImageFileId() != null) {
            vendor.setCoverImage(onboarding.replaceImage(vendor.getCoverImage(), request.coverImageFileId(),
                    FilePurpose.BUSINESS_IMAGE, userId));
        }
        vendorRepository.flush();
        log.info("Food vendor images updated: vendorId={}", vendor.getId());
        return profile(vendor);
    }

    /** Replaces the customer-facing outlet settings (name, cuisines, timings, charges). */
    @Transactional
    public FoodVendorProfileResponse updateOutlet(UUID userId, UpdateFoodVendorOutletRequest request) {
        FoodVendor vendor = myVendor(userId);
        vendor.setOutletName(request.outletName().trim());
        vendor.setFoodPreference(request.foodPreference());
        vendor.setCuisines(normalizeCuisines(request.cuisines()));
        vendor.setAvgPreparationMinutes(request.avgPreparationMinutes());
        vendor.setMinOrderAmount(request.minOrderAmount());
        vendor.setPackagingCharge(request.packagingCharge());
        vendor.setOpeningTime(request.openingTime());
        vendor.setClosingTime(request.closingTime());
        vendorRepository.flush();
        log.info("Food vendor outlet settings updated: vendorId={}", vendor.getId());
        return profile(vendor);
    }

    @Transactional
    public FoodVendorProfileResponse setAcceptingOrders(UUID userId, boolean acceptingOrders) {
        FoodVendor vendor = myVendor(userId);
        onboarding.setAcceptingOrders(vendor, acceptingOrders);
        vendorRepository.flush();
        log.info("Food vendor acceptingOrders={}: vendorId={}", acceptingOrders, vendor.getId());
        return profile(vendor);
    }

    /** Full vendor view including documents (inside a transaction). */
    FoodVendorResponse view(FoodVendor vendor) {
        return FoodVendorResponse.from(vendor, vendor.getLogoUrl(), vendor.getCoverImageUrl(),
                documentRepository.findByVendorIdOrderByCreatedAtAsc(vendor.getId())
                        .stream().map(onboarding::toResponse).toList());
    }

    FoodVendorProfileResponse profile(FoodVendor vendor) {
        return new FoodVendorProfileResponse(UserResponse.from(vendor.getUser()), view(vendor));
    }

    private FoodVendorDocument newDocument(FoodVendor vendor, MerchantDocumentRequest request, StoredFile file) {
        FoodVendorDocument document = onboarding.fillDocument(new FoodVendorDocument(), request, file);
        document.setVendor(vendor);
        return document;
    }

    private FoodVendor myVendor(UUID userId) {
        return vendorRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.FOOD_VENDOR_NOT_FOUND));
    }

    /** Trims, collapses whitespace and removes case-insensitive duplicates (first spelling wins). */
    static List<String> normalizeCuisines(List<String> cuisines) {
        Map<String, String> unique = new LinkedHashMap<>();
        for (String cuisine : cuisines) {
            String clean = cuisine.trim().replaceAll("\\s+", " ");
            unique.putIfAbsent(clean.toLowerCase(Locale.ROOT), clean);
        }
        return new ArrayList<>(unique.values());
    }
}
