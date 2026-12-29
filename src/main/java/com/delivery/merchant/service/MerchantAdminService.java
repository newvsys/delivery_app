package com.delivery.merchant.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.fleet.dto.DocumentDecisionRequest;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.dto.VerificationDecisionRequest;
import com.delivery.fleet.model.DocumentStatus;
import com.delivery.fleet.model.VerificationStatus;
import com.delivery.fleet.service.FleetMapper;
import com.delivery.fleet.service.VerificationRules;
import com.delivery.merchant.dto.FoodVendorProfileResponse;
import com.delivery.merchant.dto.FulfilmentCenterProfileResponse;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.merchant.model.MerchantBusiness;
import com.delivery.merchant.model.MerchantDocument;
import com.delivery.merchant.repository.FoodVendorDocumentRepository;
import com.delivery.merchant.repository.FoodVendorRepository;
import com.delivery.merchant.repository.FulfilmentCenterDocumentRepository;
import com.delivery.merchant.repository.FulfilmentCenterRepository;
import com.delivery.user.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Admin review (KYC) of food vendors, grocery fulfilment centers and their documents. */
@Slf4j
@Service
@RequiredArgsConstructor
public class MerchantAdminService {

    private final FoodVendorRepository vendorRepository;
    private final FoodVendorDocumentRepository vendorDocumentRepository;
    private final FulfilmentCenterRepository centerRepository;
    private final FulfilmentCenterDocumentRepository centerDocumentRepository;
    private final FoodVendorService vendorService;
    private final FulfilmentCenterService centerService;
    private final MerchantOnboarding onboarding;

    // ---------------------------------------------------------------- food vendors

    @Transactional(readOnly = true)
    public PageResponse<FoodVendorProfileResponse> listVendors(VerificationStatus status, Pageable pageable) {
        Page<FoodVendor> page = status == null
                ? vendorRepository.findAllBy(pageable)
                : vendorRepository.findByVerificationStatus(status, pageable);
        return PageResponse.from(page.map(vendorService::profile));
    }

    @Transactional(readOnly = true)
    public FoodVendorProfileResponse getVendor(UUID vendorId) {
        return vendorService.profile(loadVendor(vendorId));
    }

    @Transactional
    public FoodVendorProfileResponse decideVendor(UUID adminId, UUID vendorId, VerificationDecisionRequest decision) {
        FoodVendor vendor = loadVendor(vendorId);
        VerificationStatus previous = applyDecision(vendor, adminId, decision,
                vendorDocumentRepository.findByVendorIdOrderByCreatedAtAsc(vendorId));
        vendorRepository.flush();
        log.info("Food vendor verification {} -> {}: vendorId={} adminId={}", previous, decision.status(), vendorId, adminId);
        return vendorService.profile(vendor);
    }

    @Transactional
    public DocumentResponse decideVendorDocument(UUID adminId, UUID vendorId, UUID documentId,
                                                 DocumentDecisionRequest decision) {
        MerchantDocument document = vendorDocumentRepository.findByIdAndVendorId(documentId, vendorId)
                .orElseThrow(() -> new ApiException(ErrorCode.DOCUMENT_NOT_FOUND));
        applyDecision(document, adminId, decision);
        vendorDocumentRepository.flush();
        log.info("Food vendor document {}: vendorId={} documentId={} adminId={}", decision.status(), vendorId, documentId, adminId);
        return onboarding.toResponse(document);
    }

    // ---------------------------------------------------------------- fulfilment centers

    @Transactional(readOnly = true)
    public PageResponse<FulfilmentCenterProfileResponse> listCenters(VerificationStatus status, Pageable pageable) {
        Page<FulfilmentCenter> page = status == null
                ? centerRepository.findAllBy(pageable)
                : centerRepository.findByVerificationStatus(status, pageable);
        return PageResponse.from(page.map(centerService::profile));
    }

    @Transactional(readOnly = true)
    public FulfilmentCenterProfileResponse getCenter(UUID centerId) {
        return centerService.profile(loadCenter(centerId));
    }

    @Transactional
    public FulfilmentCenterProfileResponse decideCenter(UUID adminId, UUID centerId, VerificationDecisionRequest decision) {
        FulfilmentCenter center = loadCenter(centerId);
        VerificationStatus previous = applyDecision(center, adminId, decision,
                centerDocumentRepository.findByCenterIdOrderByCreatedAtAsc(centerId));
        centerRepository.flush();
        log.info("Fulfilment center verification {} -> {}: centerId={} adminId={}", previous, decision.status(), centerId, adminId);
        return centerService.profile(center);
    }

    @Transactional
    public DocumentResponse decideCenterDocument(UUID adminId, UUID centerId, UUID documentId,
                                                 DocumentDecisionRequest decision) {
        MerchantDocument document = centerDocumentRepository.findByIdAndCenterId(documentId, centerId)
                .orElseThrow(() -> new ApiException(ErrorCode.DOCUMENT_NOT_FOUND));
        applyDecision(document, adminId, decision);
        centerDocumentRepository.flush();
        log.info("Fulfilment center document {}: centerId={} documentId={} adminId={}", decision.status(), centerId, documentId, adminId);
        return onboarding.toResponse(document);
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Validates and applies an admin decision. Activation requires every document reviewed and at least one
     * verified; any status other than ACTIVE also closes the business for new orders.
     */
    private static VerificationStatus applyDecision(MerchantBusiness business, UUID adminId,
                                                    VerificationDecisionRequest decision,
                                                    List<? extends MerchantDocument> documents) {
        VerificationStatus previous = business.getVerificationStatus();
        VerificationRules.validateDecision(previous, decision,
                documents.stream().map(MerchantDocument::getStatus).toList());
        business.setVerificationStatus(decision.status());
        business.setVerificationNote(FleetMapper.trimToNull(decision.note()));
        business.setVerifiedBy(adminId);
        business.setVerifiedAt(Instant.now());
        if (decision.status() != VerificationStatus.ACTIVE) {
            business.setAcceptingOrders(false);
        }
        return previous;
    }

    private static void applyDecision(MerchantDocument document, UUID adminId, DocumentDecisionRequest decision) {
        if (decision.status() == DocumentStatus.PENDING) {
            throw new ApiException(ErrorCode.OPERATION_NOT_ALLOWED, "status must be VERIFIED or REJECTED.");
        }
        if (decision.status() == DocumentStatus.REJECTED && (decision.reason() == null || decision.reason().isBlank())) {
            throw new ApiException(ErrorCode.OPERATION_NOT_ALLOWED, "reason is required when rejecting a document.");
        }
        document.setStatus(decision.status());
        document.setRejectionReason(decision.status() == DocumentStatus.REJECTED ? decision.reason().trim() : null);
        document.setVerifiedBy(adminId);
        document.setVerifiedAt(Instant.now());
    }

    private FoodVendor loadVendor(UUID vendorId) {
        return vendorRepository.findWithUserById(vendorId)
                .orElseThrow(() -> new ApiException(ErrorCode.FOOD_VENDOR_NOT_FOUND));
    }

    private FulfilmentCenter loadCenter(UUID centerId) {
        return centerRepository.findWithUserById(centerId)
                .orElseThrow(() -> new ApiException(ErrorCode.FULFILMENT_CENTER_NOT_FOUND));
    }
}

