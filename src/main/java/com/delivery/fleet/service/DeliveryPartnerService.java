package com.delivery.fleet.service;

import com.delivery.auth.service.AuthResult;
import com.delivery.auth.service.AuthService;
import com.delivery.auth.service.ClientContext;
import com.delivery.auth.service.NewAccount;
import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.IdentifierNormalizer;
import com.delivery.fleet.dto.DeliveryPartnerProfileResponse;
import com.delivery.fleet.dto.DeliveryPartnerRegistrationRequest;
import com.delivery.fleet.dto.DeliveryPartnerResponse;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.dto.PartnerDocumentRequest;
import com.delivery.fleet.dto.PartnerRiderResponse;
import com.delivery.fleet.model.DeliveryPartner;
import com.delivery.fleet.model.DeliveryPartnerDocument;
import com.delivery.fleet.model.DeliveryPartnerPersonMapping;
import com.delivery.fleet.model.PartnerPersonStatus;
import com.delivery.fleet.repository.DeliveryPartnerDocumentRepository;
import com.delivery.fleet.repository.DeliveryPartnerPersonMappingRepository;
import com.delivery.fleet.repository.DeliveryPartnerRepository;
import com.delivery.fleet.repository.DeliveryPersonRepository;
import com.delivery.storage.model.FilePurpose;
import com.delivery.storage.model.StoredFile;
import com.delivery.storage.service.FileStorageService;
import com.delivery.user.dto.PageResponse;
import com.delivery.user.dto.UserResponse;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import com.delivery.verification.service.PhoneVerificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Delivery partner (company / fleet owner) registration and self-service:
 * profile, business documents and the riders that work for the partner.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryPartnerService {

    public static final int MAX_DOCUMENTS = 20;

    private static final String CODE_PREFIX = "DP";
    private static final char[] CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuthService authService;
    private final PhoneVerificationService phoneVerificationService;
    private final DeliveryPartnerRepository partnerRepository;
    private final DeliveryPartnerDocumentRepository documentRepository;
    private final DeliveryPartnerPersonMappingRepository mappingRepository;
    private final DeliveryPersonRepository personRepository;
    private final FileStorageService fileStorageService;

    public record Registration(AuthResult auth, DeliveryPartnerResponse partner) {
    }

    /**
     * Creates the login account (role DELIVERY_PARTNER), the partner profile (PENDING) and its
     * documents in one transaction, then signs the contact person in.
     */
    @Transactional
    public Registration register(DeliveryPartnerRegistrationRequest request, ClientContext client) {
        phoneVerificationService.consume(request.phoneVerificationId(),
                IdentifierNormalizer.normalizePhone(request.phone()));

        String gstin = FleetMapper.upperOrNull(request.gstin());
        if (gstin != null && partnerRepository.existsByGstin(gstin)) {
            throw new ApiException(ErrorCode.GSTIN_ALREADY_REGISTERED);
        }

        User user = authService.createAccount(
                new NewAccount(request.fullName(), request.email(), request.phone(), request.password()),
                Role.DELIVERY_PARTNER);
        user.setPhoneVerified(true);

        DeliveryPartner partner = new DeliveryPartner();
        partner.setUser(user);
        partner.setPartnerCode(newPartnerCode());
        partner.setBusinessName(request.businessName().trim());
        partner.setBusinessType(request.businessType());
        partner.setGstin(gstin);
        partner.setPan(request.pan().toUpperCase(Locale.ROOT));
        partner.setAddress(FleetMapper.toAddress(request.address()));
        partner.setBankAccount(FleetMapper.toBankAccount(request.bankAccount()));
        partner.setTermsAcceptedAt(Instant.now());
        partner = partnerRepository.saveAndFlush(partner);

        if (request.documents() != null) {
            for (PartnerDocumentRequest document : request.documents()) {
                StoredFile file = fileStorageService.claimForRegistration(document.fileId(),
                        FilePurpose.REGISTRATION_DOCUMENT, request.phoneVerificationId(), user.getId());
                documentRepository.save(FleetMapper.toDocument(partner, document, file));
            }
            documentRepository.flush();
        }

        AuthResult auth = authService.signIn(user, client);
        log.info("Delivery partner registered: userId={} partnerId={} partnerCode={}",
                user.getId(), partner.getId(), partner.getPartnerCode());
        return new Registration(auth, view(partner));
    }

    @Transactional(readOnly = true)
    public DeliveryPartnerProfileResponse getMyProfile(UUID userId) {
        DeliveryPartner partner = myPartner(userId);
        return new DeliveryPartnerProfileResponse(UserResponse.from(partner.getUser()), view(partner));
    }

    @Transactional
    public DocumentResponse addDocument(UUID userId, PartnerDocumentRequest request) {
        DeliveryPartner partner = myPartner(userId);
        if (documentRepository.countByPartnerId(partner.getId()) >= MAX_DOCUMENTS) {
            throw new ApiException(ErrorCode.LIMIT_REACHED, "At most " + MAX_DOCUMENTS + " documents can be uploaded.");
        }
        StoredFile file = fileStorageService.claimForUser(request.fileId(), FilePurpose.REGISTRATION_DOCUMENT, userId);
        DeliveryPartnerDocument document = documentRepository.saveAndFlush(FleetMapper.toDocument(partner, request, file));
        partner.setVerificationStatus(VerificationRules.afterNewDocument(partner.getVerificationStatus()));
        log.info("Partner document added: partnerId={} documentId={} type={}",
                partner.getId(), document.getId(), document.getDocumentType());
        return documentView(document);
    }

    /** Riders associated with (or requesting to join) the signed-in partner. Requires an ACTIVE partner. */
    @Transactional(readOnly = true)
    public PageResponse<PartnerRiderResponse> listRiders(UUID userId, PartnerPersonStatus status, Pageable pageable) {
        DeliveryPartner partner = myPartner(userId);
        VerificationRules.requireActive(partner.getVerificationStatus());
        Page<DeliveryPartnerPersonMapping> page = status == null
                ? mappingRepository.findByPartnerId(partner.getId(), pageable)
                : mappingRepository.findByPartnerIdAndStatus(partner.getId(), status, pageable);
        return PageResponse.from(page.map(PartnerRiderResponse::from));
    }

    /**
     * Partner decision on a rider association:
     * PENDING -> ACTIVE (approve) / REJECTED, ACTIVE -> ENDED (remove the rider).
     */
    @Transactional
    public PartnerRiderResponse updateRiderStatus(UUID userId, UUID associationId, PartnerPersonStatus target) {
        DeliveryPartner partner = myPartner(userId);
        VerificationRules.requireActive(partner.getVerificationStatus());
        DeliveryPartnerPersonMapping mapping = mappingRepository.findById(associationId)
                .filter(m -> m.getPartner().getId().equals(partner.getId()))
                .orElseThrow(() -> new ApiException(ErrorCode.PARTNER_ASSOCIATION_NOT_FOUND));

        PartnerPersonStatus current = mapping.getStatus();
        Instant now = Instant.now();
        switch (target) {
            case ACTIVE -> {
                requireTransition(current, PartnerPersonStatus.PENDING, target);
                // lock the rider so two partners cannot activate the same rider concurrently
                personRepository.findByIdForUpdate(mapping.getPerson().getId());
                if (mappingRepository.existsByPersonIdAndStatus(mapping.getPerson().getId(), PartnerPersonStatus.ACTIVE)) {
                    throw new ApiException(ErrorCode.ALREADY_WITH_PARTNER);
                }
                mapping.setJoinedAt(now);
                mapping.setEndedAt(null);
            }
            case REJECTED -> requireTransition(current, PartnerPersonStatus.PENDING, target);
            case ENDED -> {
                requireTransition(current, PartnerPersonStatus.ACTIVE, target);
                mapping.setEndedAt(now);
            }
            default -> throw new ApiException(ErrorCode.OPERATION_NOT_ALLOWED,
                    "status must be ACTIVE, REJECTED or ENDED.");
        }
        mapping.setStatus(target);
        mappingRepository.flush();
        log.info("Rider association {} -> {}: partnerId={} associationId={}", current, target, partner.getId(), associationId);
        return PartnerRiderResponse.from(mapping);
    }

    /** Full partner view including documents (callers must be inside a transaction). */
    DeliveryPartnerResponse view(DeliveryPartner partner) {
        List<DocumentResponse> documents = documentRepository.findByPartnerIdOrderByCreatedAtAsc(partner.getId())
                .stream().map(this::documentView).toList();
        return DeliveryPartnerResponse.from(partner, documents);
    }

    DocumentResponse documentView(DeliveryPartnerDocument document) {
        return DocumentResponse.from(document, fileStorageService.documentUrl(document.getFile(), document.getFileUrl()));
    }

    private DeliveryPartner myPartner(UUID userId) {
        return partnerRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.DELIVERY_PARTNER_NOT_FOUND));
    }

    private static void requireTransition(PartnerPersonStatus current, PartnerPersonStatus required,
                                          PartnerPersonStatus target) {
        if (current != required) {
            throw new ApiException(ErrorCode.OPERATION_NOT_ALLOWED,
                    "Cannot change a " + current + " association to " + target + ".");
        }
    }

    private String newPartnerCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder code = new StringBuilder(CODE_PREFIX);
            for (int i = 0; i < 6; i++) {
                code.append(CODE_ALPHABET[RANDOM.nextInt(CODE_ALPHABET.length)]);
            }
            if (!partnerRepository.existsByPartnerCode(code.toString())) {
                return code.toString();
            }
        }
        throw new IllegalStateException("Could not generate a unique partner code");
    }
}

