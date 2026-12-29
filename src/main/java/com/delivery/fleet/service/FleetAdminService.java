package com.delivery.fleet.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.fleet.dto.DeliveryPartnerProfileResponse;
import com.delivery.fleet.dto.DeliveryPersonProfileResponse;
import com.delivery.fleet.dto.DocumentDecisionRequest;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.dto.VerificationDecisionRequest;
import com.delivery.fleet.model.AvailabilityStatus;
import com.delivery.fleet.model.DeliveryPartner;
import com.delivery.fleet.model.DeliveryPartnerDocument;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.fleet.model.DeliveryPersonDocument;
import com.delivery.fleet.model.DocumentStatus;
import com.delivery.fleet.model.EngagementType;
import com.delivery.fleet.model.VerificationStatus;
import com.delivery.fleet.repository.DeliveryPartnerDocumentRepository;
import com.delivery.fleet.repository.DeliveryPartnerRepository;
import com.delivery.fleet.repository.DeliveryPersonDocumentRepository;
import com.delivery.fleet.repository.DeliveryPersonRepository;
import com.delivery.fleet.repository.DeliveryVehicleRepository;
import com.delivery.user.dto.PageResponse;
import com.delivery.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Admin review (KYC) of delivery partners, delivery persons and their documents. */
@Slf4j
@Service
@RequiredArgsConstructor
public class FleetAdminService {

    private final DeliveryPartnerRepository partnerRepository;
    private final DeliveryPartnerDocumentRepository partnerDocumentRepository;
    private final DeliveryPersonRepository personRepository;
    private final DeliveryPersonDocumentRepository personDocumentRepository;
    private final DeliveryVehicleRepository vehicleRepository;
    private final DeliveryPartnerService partnerService;
    private final DeliveryPersonService personService;

    // ---------------------------------------------------------------- partners

    @Transactional(readOnly = true)
    public PageResponse<DeliveryPartnerProfileResponse> listPartners(VerificationStatus status, Pageable pageable) {
        Page<DeliveryPartner> page = status == null
                ? partnerRepository.findAllBy(pageable)
                : partnerRepository.findByVerificationStatus(status, pageable);
        return PageResponse.from(page.map(this::partnerProfile));
    }

    @Transactional(readOnly = true)
    public DeliveryPartnerProfileResponse getPartner(UUID partnerId) {
        return partnerProfile(loadPartner(partnerId));
    }

    /**
     * Admin decision on a partner. Activation (-> ACTIVE) requires every document reviewed and at least one
     * verified; REJECTED / SUSPENDED require a note.
     */
    @Transactional
    public DeliveryPartnerProfileResponse decidePartner(UUID adminId, UUID partnerId, VerificationDecisionRequest decision) {
        DeliveryPartner partner = loadPartner(partnerId);
        VerificationStatus previous = partner.getVerificationStatus();
        VerificationRules.validateDecision(previous, decision,
                partnerDocumentRepository.findByPartnerIdOrderByCreatedAtAsc(partnerId).stream()
                        .map(DeliveryPartnerDocument::getStatus).toList());
        partner.setVerificationStatus(decision.status());
        partner.setVerificationNote(FleetMapper.trimToNull(decision.note()));
        partner.setVerifiedBy(adminId);
        partner.setVerifiedAt(Instant.now());
        partnerRepository.flush();
        log.info("Delivery partner verification {} -> {}: partnerId={} adminId={}",
                previous, decision.status(), partnerId, adminId);
        return partnerProfile(partner);
    }

    @Transactional
    public DocumentResponse decidePartnerDocument(UUID adminId, UUID partnerId, UUID documentId,
                                                  DocumentDecisionRequest decision) {
        DeliveryPartnerDocument document = partnerDocumentRepository.findByIdAndPartnerId(documentId, partnerId)
                .orElseThrow(() -> new ApiException(ErrorCode.DOCUMENT_NOT_FOUND));
        validate(decision);
        document.setStatus(decision.status());
        document.setRejectionReason(decision.status() == DocumentStatus.REJECTED ? decision.reason().trim() : null);
        document.setVerifiedBy(adminId);
        document.setVerifiedAt(Instant.now());
        partnerDocumentRepository.flush();
        log.info("Partner document {}: partnerId={} documentId={} adminId={}", decision.status(), partnerId, documentId, adminId);
        return partnerService.documentView(document);
    }

    // ---------------------------------------------------------------- persons

    @Transactional(readOnly = true)
    public PageResponse<DeliveryPersonProfileResponse> listPersons(VerificationStatus status,
                                                                   EngagementType engagementType, Pageable pageable) {
        Page<DeliveryPerson> page;
        if (status != null && engagementType != null) {
            page = personRepository.findByVerificationStatusAndEngagementType(status, engagementType, pageable);
        } else if (status != null) {
            page = personRepository.findByVerificationStatus(status, pageable);
        } else if (engagementType != null) {
            page = personRepository.findByEngagementType(engagementType, pageable);
        } else {
            page = personRepository.findAllBy(pageable);
        }
        return PageResponse.from(page.map(this::personProfile));
    }

    @Transactional(readOnly = true)
    public DeliveryPersonProfileResponse getPerson(UUID personId) {
        return personProfile(loadPerson(personId));
    }

    /**
     * Admin decision on a rider. Activation requires every document reviewed and at least one verified, and also
     * activates the rider's pending vehicles. A rider that is no longer active is set OFFLINE.
     */
    @Transactional
    public DeliveryPersonProfileResponse decidePerson(UUID adminId, UUID personId, VerificationDecisionRequest decision) {
        DeliveryPerson person = loadPerson(personId);
        VerificationStatus previous = person.getVerificationStatus();
        VerificationRules.validateDecision(previous, decision,
                personDocumentRepository.findByPersonIdOrderByCreatedAtAsc(personId).stream()
                        .map(DeliveryPersonDocument::getStatus).toList());
        person.setVerificationStatus(decision.status());
        person.setVerificationNote(FleetMapper.trimToNull(decision.note()));
        person.setVerifiedBy(adminId);
        person.setVerifiedAt(Instant.now());
        if (decision.status() == VerificationStatus.ACTIVE) {
            vehicleRepository.findByPersonIdOrderByCreatedAtAsc(personId).stream()
                    .filter(v -> v.getVerificationStatus() == VerificationStatus.PENDING)
                    .forEach(v -> v.setVerificationStatus(VerificationStatus.ACTIVE));
        } else {
            person.setAvailabilityStatus(AvailabilityStatus.OFFLINE);
        }
        personRepository.flush();
        log.info("Delivery person verification {} -> {}: personId={} adminId={}",
                previous, decision.status(), personId, adminId);
        return personProfile(person);
    }

    @Transactional
    public DocumentResponse decidePersonDocument(UUID adminId, UUID personId, UUID documentId,
                                                 DocumentDecisionRequest decision) {
        DeliveryPersonDocument document = personDocumentRepository.findByIdAndPersonId(documentId, personId)
                .orElseThrow(() -> new ApiException(ErrorCode.DOCUMENT_NOT_FOUND));
        validate(decision);
        document.setStatus(decision.status());
        document.setRejectionReason(decision.status() == DocumentStatus.REJECTED ? decision.reason().trim() : null);
        document.setVerifiedBy(adminId);
        document.setVerifiedAt(Instant.now());
        personDocumentRepository.flush();
        log.info("Rider document {}: personId={} documentId={} adminId={}", decision.status(), personId, documentId, adminId);
        return personService.documentView(document);
    }

    // ---------------------------------------------------------------- helpers

    private static void validate(DocumentDecisionRequest decision) {
        if (decision.status() == DocumentStatus.PENDING) {
            throw new ApiException(ErrorCode.OPERATION_NOT_ALLOWED, "status must be VERIFIED or REJECTED.");
        }
        if (decision.status() == DocumentStatus.REJECTED && (decision.reason() == null || decision.reason().isBlank())) {
            throw new ApiException(ErrorCode.OPERATION_NOT_ALLOWED, "reason is required when rejecting a document.");
        }
    }

    private DeliveryPartner loadPartner(UUID partnerId) {
        return partnerRepository.findWithUserById(partnerId)
                .orElseThrow(() -> new ApiException(ErrorCode.DELIVERY_PARTNER_NOT_FOUND));
    }

    private DeliveryPerson loadPerson(UUID personId) {
        return personRepository.findWithUserById(personId)
                .orElseThrow(() -> new ApiException(ErrorCode.DELIVERY_PERSON_NOT_FOUND));
    }

    private DeliveryPartnerProfileResponse partnerProfile(DeliveryPartner partner) {
        return new DeliveryPartnerProfileResponse(UserResponse.from(partner.getUser()), partnerService.view(partner));
    }

    private DeliveryPersonProfileResponse personProfile(DeliveryPerson person) {
        return new DeliveryPersonProfileResponse(UserResponse.from(person.getUser()), personService.view(person));
    }
}

