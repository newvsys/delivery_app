package com.delivery.merchant.service;

import com.delivery.auth.service.AuthResult;
import com.delivery.auth.service.AuthService;
import com.delivery.auth.service.ClientContext;
import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.grocery.model.StorageType;
import com.delivery.grocery.repository.GroceryProductRepository;
import com.delivery.merchant.dto.FulfilmentCenterProfileResponse;
import com.delivery.merchant.dto.FulfilmentCenterRegistrationRequest;
import com.delivery.merchant.dto.FulfilmentCenterResponse;
import com.delivery.merchant.dto.MerchantDocumentRequest;
import com.delivery.merchant.dto.UpdateFulfilmentCenterSettingsRequest;
import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.merchant.model.FulfilmentCenterDocument;
import com.delivery.merchant.repository.FulfilmentCenterDocumentRepository;
import com.delivery.merchant.repository.FulfilmentCenterRepository;
import com.delivery.storage.model.FilePurpose;
import com.delivery.storage.model.StoredFile;
import com.delivery.user.dto.UserResponse;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.UUID;

/** Grocery fulfilment center / dark store registration and self-service (instant grocery). */
@Slf4j
@Service
@RequiredArgsConstructor
public class FulfilmentCenterService {

    private static final String CODE_PREFIX = "FC";
    private static final char[] CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MerchantOnboarding onboarding;
    private final AuthService authService;
    private final FulfilmentCenterRepository centerRepository;
    private final FulfilmentCenterDocumentRepository documentRepository;
    private final GroceryProductRepository productRepository;

    public record Registration(AuthResult auth, FulfilmentCenterResponse center) {
    }

    /**
     * Creates the login account (role FULFILMENT_CENTER), the center (PENDING, not accepting orders),
     * its documents and image in one transaction, then signs the center manager in.
     */
    @Transactional
    public Registration register(FulfilmentCenterRegistrationRequest request, ClientContext client) {
        User user = onboarding.createAccount(request, Role.FULFILMENT_CENTER);

        FulfilmentCenter center = new FulfilmentCenter();
        onboarding.applyCommon(center, request, user);
        center.setCenterCode(newCenterCode());
        center.setCenterName(request.centerName().trim());
        center.setServiceRadiusKm(request.serviceRadiusKm());
        center.setStorageAreaSqFt(request.storageAreaSqFt());
        center.setHasChilledStorage(Boolean.TRUE.equals(request.hasChilledStorage()));
        center.setHasFrozenStorage(Boolean.TRUE.equals(request.hasFrozenStorage()));
        center.setAvgDispatchMinutes(request.avgDispatchMinutes());
        center.setMaxOrdersPerHour(request.maxOrdersPerHour());
        center.setImage(onboarding.claimRegistrationImage(request.imageFileId(), FilePurpose.BUSINESS_IMAGE, request, user));
        center = centerRepository.saveAndFlush(center);

        if (request.documents() != null) {
            for (MerchantDocumentRequest document : request.documents()) {
                StoredFile file = onboarding.claimRegistrationDocument(document.fileId(), request, user);
                documentRepository.save(newDocument(center, document, file));
            }
            documentRepository.flush();
        }

        AuthResult auth = authService.signIn(user, client);
        log.info("Fulfilment center registered: userId={} centerId={} centerCode={}",
                user.getId(), center.getId(), center.getCenterCode());
        return new Registration(auth, view(center));
    }

    @Transactional(readOnly = true)
    public FulfilmentCenterProfileResponse getMyProfile(UUID userId) {
        return profile(myCenter(userId));
    }

    @Transactional
    public DocumentResponse addDocument(UUID userId, MerchantDocumentRequest request) {
        FulfilmentCenter center = myCenter(userId);
        if (documentRepository.countByCenterId(center.getId()) >= MerchantOnboarding.MAX_DOCUMENTS) {
            throw new ApiException(ErrorCode.LIMIT_REACHED,
                    "At most " + MerchantOnboarding.MAX_DOCUMENTS + " documents can be uploaded.");
        }
        StoredFile file = onboarding.claimUserFile(request.fileId(), FilePurpose.REGISTRATION_DOCUMENT, userId);
        FulfilmentCenterDocument document = documentRepository.saveAndFlush(newDocument(center, request, file));
        onboarding.reopenReviewIfRejected(center);
        log.info("Fulfilment center document added: centerId={} documentId={} type={}",
                center.getId(), document.getId(), document.getDocumentType());
        return onboarding.toResponse(document);
    }

    /** Sets / replaces the center photo (uploaded via POST /v1/uploads, purpose BUSINESS_IMAGE). */
    @Transactional
    public FulfilmentCenterProfileResponse updateImage(UUID userId, UUID fileId) {
        FulfilmentCenter center = myCenter(userId);
        center.setImage(onboarding.replaceImage(center.getImage(), fileId, FilePurpose.BUSINESS_IMAGE, userId));
        centerRepository.flush();
        log.info("Fulfilment center image updated: centerId={}", center.getId());
        return profile(center);
    }

    /**
     * Replaces the operational settings (name, delivery radius, storage, dispatch time, capacity, hours). Chilled /
     * frozen storage cannot be switched off while active products need it.
     */
    @Transactional
    public FulfilmentCenterProfileResponse updateSettings(UUID userId, UpdateFulfilmentCenterSettingsRequest request) {
        FulfilmentCenter center = myCenter(userId);
        boolean chilled = Boolean.TRUE.equals(request.hasChilledStorage());
        boolean frozen = Boolean.TRUE.equals(request.hasFrozenStorage());
        if (!chilled && productRepository.existsByCenterIdAndStorageTypeAndActiveTrue(center.getId(), StorageType.CHILLED)) {
            throw new ApiException(ErrorCode.STORAGE_NOT_SUPPORTED,
                    "Chilled storage cannot be turned off while active CHILLED products exist.");
        }
        if (!frozen && productRepository.existsByCenterIdAndStorageTypeAndActiveTrue(center.getId(), StorageType.FROZEN)) {
            throw new ApiException(ErrorCode.STORAGE_NOT_SUPPORTED,
                    "Frozen storage cannot be turned off while active FROZEN products exist.");
        }
        center.setCenterName(request.centerName().trim());
        center.setServiceRadiusKm(request.serviceRadiusKm());
        center.setStorageAreaSqFt(request.storageAreaSqFt());
        center.setHasChilledStorage(chilled);
        center.setHasFrozenStorage(frozen);
        center.setAvgDispatchMinutes(request.avgDispatchMinutes());
        center.setMaxOrdersPerHour(request.maxOrdersPerHour());
        center.setOpeningTime(request.openingTime());
        center.setClosingTime(request.closingTime());
        centerRepository.flush();
        log.info("Fulfilment center settings updated: centerId={}", center.getId());
        return profile(center);
    }

    @Transactional
    public FulfilmentCenterProfileResponse setAcceptingOrders(UUID userId, boolean acceptingOrders) {
        FulfilmentCenter center = myCenter(userId);
        onboarding.setAcceptingOrders(center, acceptingOrders);
        centerRepository.flush();
        log.info("Fulfilment center acceptingOrders={}: centerId={}", acceptingOrders, center.getId());
        return profile(center);
    }

    /** Full center view including documents (inside a transaction). */
    FulfilmentCenterResponse view(FulfilmentCenter center) {
        return FulfilmentCenterResponse.from(center, center.getImageUrl(),
                documentRepository.findByCenterIdOrderByCreatedAtAsc(center.getId())
                        .stream().map(onboarding::toResponse).toList());
    }

    FulfilmentCenterProfileResponse profile(FulfilmentCenter center) {
        return new FulfilmentCenterProfileResponse(UserResponse.from(center.getUser()), view(center));
    }

    private FulfilmentCenterDocument newDocument(FulfilmentCenter center, MerchantDocumentRequest request,
                                                 StoredFile file) {
        FulfilmentCenterDocument document = onboarding.fillDocument(new FulfilmentCenterDocument(), request, file);
        document.setCenter(center);
        return document;
    }

    private FulfilmentCenter myCenter(UUID userId) {
        return centerRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.FULFILMENT_CENTER_NOT_FOUND));
    }

    private String newCenterCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder code = new StringBuilder(CODE_PREFIX);
            for (int i = 0; i < 6; i++) {
                code.append(CODE_ALPHABET[RANDOM.nextInt(CODE_ALPHABET.length)]);
            }
            if (!centerRepository.existsByCenterCode(code.toString())) {
                return code.toString();
            }
        }
        throw new IllegalStateException("Could not generate a unique fulfilment center code");
    }
}
