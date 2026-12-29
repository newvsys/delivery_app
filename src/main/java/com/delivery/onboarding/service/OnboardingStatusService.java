package com.delivery.onboarding.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.fleet.model.DocumentStatus;
import com.delivery.fleet.model.VerificationStatus;
import com.delivery.fleet.repository.DeliveryPartnerDocumentRepository;
import com.delivery.fleet.repository.DeliveryPartnerRepository;
import com.delivery.fleet.repository.DeliveryPersonDocumentRepository;
import com.delivery.fleet.repository.DeliveryPersonRepository;
import com.delivery.merchant.repository.FoodVendorDocumentRepository;
import com.delivery.merchant.repository.FoodVendorRepository;
import com.delivery.merchant.repository.FulfilmentCenterDocumentRepository;
import com.delivery.merchant.repository.FulfilmentCenterRepository;
import com.delivery.onboarding.dto.OnboardingStatusResponse;
import com.delivery.onboarding.dto.OnboardingStatusResponse.DocumentSummary;
import com.delivery.onboarding.dto.PendingReviewSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Onboarding status of delivery partners, riders, food vendors and fulfilment centers: what the signed-in
 * account sees while waiting for approval, and the admin review queue size.
 */
@Service
@RequiredArgsConstructor
public class OnboardingStatusService {

    private final DeliveryPartnerRepository partnerRepository;
    private final DeliveryPartnerDocumentRepository partnerDocumentRepository;
    private final DeliveryPersonRepository personRepository;
    private final DeliveryPersonDocumentRepository personDocumentRepository;
    private final FoodVendorRepository vendorRepository;
    private final FoodVendorDocumentRepository vendorDocumentRepository;
    private final FulfilmentCenterRepository centerRepository;
    private final FulfilmentCenterDocumentRepository centerDocumentRepository;

    /** Status of the business / rider profile owned by the given user. */
    @Transactional(readOnly = true)
    public OnboardingStatusResponse statusOf(UUID userId) {
        return partnerRepository.findByUserId(userId)
                .map(p -> response("DELIVERY_PARTNER", p.getId(), p.getBusinessName(), p.getVerificationStatus(),
                        p.getVerificationNote(), p.getVerifiedAt(),
                        partnerDocumentRepository.findByPartnerIdOrderByCreatedAtAsc(p.getId()).stream()
                                .map(d -> d.getStatus()).toList()))
                .or(() -> personRepository.findByUserId(userId)
                        .map(p -> response("DELIVERY_PERSON", p.getId(), p.getUser().getFullName(),
                                p.getVerificationStatus(), p.getVerificationNote(), p.getVerifiedAt(),
                                personDocumentRepository.findByPersonIdOrderByCreatedAtAsc(p.getId()).stream()
                                        .map(d -> d.getStatus()).toList())))
                .or(() -> vendorRepository.findByUserId(userId)
                        .map(v -> response("FOOD_VENDOR", v.getId(), v.getOutletName(), v.getVerificationStatus(),
                                v.getVerificationNote(), v.getVerifiedAt(),
                                vendorDocumentRepository.findByVendorIdOrderByCreatedAtAsc(v.getId()).stream()
                                        .map(d -> d.getStatus()).toList())))
                .or(() -> centerRepository.findByUserId(userId)
                        .map(c -> response("FULFILMENT_CENTER", c.getId(), c.getCenterName(), c.getVerificationStatus(),
                                c.getVerificationNote(), c.getVerifiedAt(),
                                centerDocumentRepository.findByCenterIdOrderByCreatedAtAsc(c.getId()).stream()
                                        .map(d -> d.getStatus()).toList())))
                .or(Optional::empty)
                .orElseThrow(() -> new ApiException(ErrorCode.OPERATION_NOT_ALLOWED,
                        "This account is not a delivery partner, delivery person, food vendor or fulfilment center."));
    }

    /** Accounts waiting for admin review. */
    @Transactional(readOnly = true)
    public PendingReviewSummaryResponse pendingReviewSummary() {
        long partners = partnerRepository.countByVerificationStatus(VerificationStatus.PENDING);
        long persons = personRepository.countByVerificationStatus(VerificationStatus.PENDING);
        long vendors = vendorRepository.countByVerificationStatus(VerificationStatus.PENDING);
        long centers = centerRepository.countByVerificationStatus(VerificationStatus.PENDING);
        return new PendingReviewSummaryResponse(partners, persons, vendors, centers,
                partners + persons + vendors + centers);
    }

    private static OnboardingStatusResponse response(String type, UUID id, String name, VerificationStatus status,
                                                     String note, Instant verifiedAt, List<DocumentStatus> documents) {
        DocumentSummary summary = new DocumentSummary(documents.size(),
                count(documents, DocumentStatus.PENDING),
                count(documents, DocumentStatus.VERIFIED),
                count(documents, DocumentStatus.REJECTED));
        return new OnboardingStatusResponse(type, id, name, status, status.isActive(), note, verifiedAt, summary,
                message(status, summary));
    }

    private static int count(List<DocumentStatus> documents, DocumentStatus status) {
        return (int) documents.stream().filter(s -> s == status).count();
    }

    private static String message(VerificationStatus status, DocumentSummary documents) {
        return switch (status) {
            case PENDING -> documents.total() == 0
                    ? "Your registration is pending. Please upload your documents so an administrator can review them."
                    : "Your registration is pending review by an administrator. You can start operating once it is approved.";
            case ACTIVE -> "Your account is active.";
            case REJECTED -> "Your registration was rejected. Please check the note and rejected documents, "
                    + "then upload corrected documents to request another review.";
            case SUSPENDED -> "Your account is suspended. Please contact support.";
        };
    }
}

