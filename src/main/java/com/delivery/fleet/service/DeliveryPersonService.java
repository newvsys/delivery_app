package com.delivery.fleet.service;

import com.delivery.auth.service.AuthResult;
import com.delivery.auth.service.AuthService;
import com.delivery.auth.service.ClientContext;
import com.delivery.auth.service.NewAccount;
import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.IdentifierNormalizer;
import com.delivery.fleet.dto.DeliveryPersonProfileResponse;
import com.delivery.fleet.dto.DeliveryPersonRegistrationRequest;
import com.delivery.fleet.dto.DeliveryPersonResponse;
import com.delivery.fleet.dto.DirectDeliveryPersonRegistrationRequest;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.dto.PartnerAssociationResponse;
import com.delivery.fleet.dto.PersonDocumentRequest;
import com.delivery.fleet.dto.VehicleRequest;
import com.delivery.fleet.dto.VehicleResponse;
import com.delivery.fleet.model.DeliveryPartner;
import com.delivery.fleet.model.DeliveryPartnerPersonMapping;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.fleet.model.DeliveryPersonDocument;
import com.delivery.fleet.model.DeliveryVehicle;
import com.delivery.fleet.model.EngagementType;
import com.delivery.fleet.model.PartnerPersonStatus;
import com.delivery.fleet.repository.DeliveryPartnerPersonMappingRepository;
import com.delivery.fleet.repository.DeliveryPartnerRepository;
import com.delivery.fleet.repository.DeliveryPersonDocumentRepository;
import com.delivery.fleet.repository.DeliveryPersonRepository;
import com.delivery.fleet.repository.DeliveryVehicleRepository;
import com.delivery.storage.model.FilePurpose;
import com.delivery.storage.model.StoredFile;
import com.delivery.storage.service.FileStorageService;
import com.delivery.user.dto.UserResponse;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import com.delivery.verification.service.PhoneVerificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Delivery person (rider) registration and self-service:
 * profile, identity / licence documents, vehicles and the association with a delivery partner.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryPersonService {

    public static final int MAX_DOCUMENTS = 20;
    public static final int MAX_VEHICLES = 5;

    private static final EnumSet<PartnerPersonStatus> OPEN_STATUSES =
            EnumSet.of(PartnerPersonStatus.PENDING, PartnerPersonStatus.ACTIVE);

    private final AuthService authService;
    private final PhoneVerificationService phoneVerificationService;
    private final DeliveryPersonRepository personRepository;
    private final DeliveryPersonDocumentRepository documentRepository;
    private final DeliveryVehicleRepository vehicleRepository;
    private final DeliveryPartnerRepository partnerRepository;
    private final DeliveryPartnerPersonMappingRepository mappingRepository;
    private final FileStorageService fileStorageService;

    public record Registration(AuthResult auth, DeliveryPersonResponse deliveryPerson) {
    }

    /**
     * Creates the login account (role DELIVERY_PERSON), the rider profile (PENDING), the optional
     * vehicle, documents and partner join request in one transaction, then signs the rider in.
     */
    @Transactional
    public Registration register(DeliveryPersonRegistrationRequest request, ClientContext client) {
        return createRider(request, EngagementType.PARTNER, client);
    }

    /**
     * Registers a direct rider who works for the platform without a delivery partner. Same flow as
     * {@link #register}, but the rider can never be associated with a partner.
     */
    @Transactional
    public Registration registerDirect(DirectDeliveryPersonRegistrationRequest request, ClientContext client) {
        return createRider(request.toRegistrationRequest(), EngagementType.DIRECT, client);
    }

    private Registration createRider(DeliveryPersonRegistrationRequest request, EngagementType engagementType,
                                     ClientContext client) {
        phoneVerificationService.consume(request.phoneVerificationId(),
                IdentifierNormalizer.normalizePhone(request.phone()));

        if (engagementType == EngagementType.DIRECT && request.partnerCode() != null) {
            throw new ApiException(ErrorCode.DIRECT_RIDER_CANNOT_JOIN_PARTNER);
        }
        DeliveryPartner partner = request.partnerCode() == null ? null : approvedPartner(request.partnerCode());
        if (request.vehicle() != null) {
            requireUniqueRegistration(request.vehicle());
        }

        User user = authService.createAccount(
                new NewAccount(request.fullName(), request.email(), request.phone(), request.password()),
                Role.DELIVERY_PERSON);
        user.setPhoneVerified(true);

        DeliveryPerson person = new DeliveryPerson();
        person.setUser(user);
        person.setEngagementType(engagementType);
        person.setDateOfBirth(request.dateOfBirth());
        person.setGender(request.gender());
        person.setAddress(FleetMapper.toAddress(request.address()));
        person.setEmergencyContactName(FleetMapper.trimToNull(request.emergencyContactName()));
        person.setEmergencyContactPhone(IdentifierNormalizer.normalizePhone(request.emergencyContactPhone()));
        person.setBankAccount(FleetMapper.toBankAccount(request.bankAccount()));
        person.setTermsAcceptedAt(Instant.now());
        if (request.profilePhotoFileId() != null) {
            person.setProfilePhoto(fileStorageService.claimForRegistration(request.profilePhotoFileId(),
                    FilePurpose.PROFILE_PHOTO, request.phoneVerificationId(), user.getId()));
        }
        person = personRepository.saveAndFlush(person);

        if (request.vehicle() != null) {
            vehicleRepository.save(FleetMapper.toVehicle(person, request.vehicle()));
        }
        if (request.documents() != null) {
            for (PersonDocumentRequest document : request.documents()) {
                StoredFile file = fileStorageService.claimForRegistration(document.fileId(),
                        FilePurpose.REGISTRATION_DOCUMENT, request.phoneVerificationId(), user.getId());
                documentRepository.save(FleetMapper.toDocument(person, document, file));
            }
        }
        if (partner != null) {
            requestToJoin(person, partner);
        }
        vehicleRepository.flush();

        AuthResult auth = authService.signIn(user, client);
        log.info("Delivery person registered: userId={} personId={} engagementType={} partnerId={}",
                user.getId(), person.getId(), engagementType, partner == null ? null : partner.getId());
        return new Registration(auth, view(person));
    }

    @Transactional(readOnly = true)
    public DeliveryPersonProfileResponse getMyProfile(UUID userId) {
        DeliveryPerson person = myPerson(userId);
        return new DeliveryPersonProfileResponse(UserResponse.from(person.getUser()), view(person));
    }

    @Transactional
    public DocumentResponse addDocument(UUID userId, PersonDocumentRequest request) {
        DeliveryPerson person = myPerson(userId);
        if (documentRepository.countByPersonId(person.getId()) >= MAX_DOCUMENTS) {
            throw new ApiException(ErrorCode.LIMIT_REACHED, "At most " + MAX_DOCUMENTS + " documents can be uploaded.");
        }
        StoredFile file = fileStorageService.claimForUser(request.fileId(), FilePurpose.REGISTRATION_DOCUMENT, userId);
        DeliveryPersonDocument document = documentRepository.saveAndFlush(FleetMapper.toDocument(person, request, file));
        person.setVerificationStatus(VerificationRules.afterNewDocument(person.getVerificationStatus()));
        log.info("Rider document added: personId={} documentId={} type={}",
                person.getId(), document.getId(), document.getDocumentType());
        return documentView(document);
    }

    /** Sets / replaces the profile photo (uploaded via POST /v1/uploads, purpose PROFILE_PHOTO). */
    @Transactional
    public DeliveryPersonProfileResponse updateProfilePhoto(UUID userId, UUID fileId) {
        DeliveryPerson person = myPerson(userId);
        StoredFile previous = person.getProfilePhoto();
        person.setProfilePhoto(fileStorageService.claimForUser(fileId, FilePurpose.PROFILE_PHOTO, userId));
        fileStorageService.discard(previous);
        personRepository.flush();
        log.info("Rider profile photo updated: personId={}", person.getId());
        return new DeliveryPersonProfileResponse(UserResponse.from(person.getUser()), view(person));
    }

    /** Adds a vehicle. Requires an ACTIVE (admin approved) rider. */
    @Transactional
    public VehicleResponse addVehicle(UUID userId, VehicleRequest request) {
        DeliveryPerson person = myPerson(userId);
        VerificationRules.requireActive(person.getVerificationStatus());
        if (vehicleRepository.countByPersonId(person.getId()) >= MAX_VEHICLES) {
            throw new ApiException(ErrorCode.LIMIT_REACHED, "At most " + MAX_VEHICLES + " vehicles can be added.");
        }
        requireUniqueRegistration(request);
        DeliveryVehicle vehicle = vehicleRepository.saveAndFlush(FleetMapper.toVehicle(person, request));
        log.info("Vehicle added: personId={} vehicleId={} type={}", person.getId(), vehicle.getId(), vehicle.getVehicleType());
        return VehicleResponse.from(vehicle);
    }

    /**
     * Requests to join an active delivery partner (status PENDING until the partner accepts).
     * Requires an ACTIVE (admin approved) rider; a partner code can also be given at registration.
     */
    @Transactional
    public PartnerAssociationResponse joinPartner(UUID userId, String partnerCode) {
        DeliveryPerson person = lockMyPerson(userId);
        if (person.getEngagementType() == EngagementType.DIRECT) {
            throw new ApiException(ErrorCode.DIRECT_RIDER_CANNOT_JOIN_PARTNER);
        }
        VerificationRules.requireActive(person.getVerificationStatus());
        DeliveryPartner partner = approvedPartner(partnerCode);
        DeliveryPartnerPersonMapping mapping = requestToJoin(person, partner);
        mappingRepository.flush();
        return PartnerAssociationResponse.from(mapping);
    }

    /** Leaves the active partner or withdraws a pending join request. */
    @Transactional
    public void leavePartner(UUID userId) {
        DeliveryPerson person = lockMyPerson(userId);
        List<DeliveryPartnerPersonMapping> open = mappingRepository.findByPersonIdAndStatusIn(person.getId(), OPEN_STATUSES);
        if (open.isEmpty()) {
            throw new ApiException(ErrorCode.PARTNER_ASSOCIATION_NOT_FOUND);
        }
        Instant now = Instant.now();
        for (DeliveryPartnerPersonMapping mapping : open) {
            mapping.setStatus(PartnerPersonStatus.ENDED);
            mapping.setEndedAt(now);
            log.info("Rider left partner: personId={} partnerId={}", person.getId(), mapping.getPartner().getId());
        }
    }

    /** Full rider view including vehicles, documents and partner associations (inside a transaction). */
    DeliveryPersonResponse view(DeliveryPerson person) {
        UUID id = person.getId();
        return DeliveryPersonResponse.from(person,
                vehicleRepository.findByPersonIdOrderByCreatedAtAsc(id).stream().map(VehicleResponse::from).toList(),
                documentRepository.findByPersonIdOrderByCreatedAtAsc(id).stream().map(this::documentView).toList(),
                mappingRepository.findByPersonIdOrderByCreatedAtDesc(id).stream()
                        .map(PartnerAssociationResponse::from).toList());
    }

    /** Document view with a fresh short-lived signed URL for the (private) file. */
    DocumentResponse documentView(DeliveryPersonDocument document) {
        return DocumentResponse.from(document, fileStorageService.documentUrl(document.getFile(), document.getFileUrl()));
    }

    private DeliveryPartnerPersonMapping requestToJoin(DeliveryPerson person, DeliveryPartner partner) {
        if (person.getEngagementType() == EngagementType.DIRECT) {
            throw new ApiException(ErrorCode.DIRECT_RIDER_CANNOT_JOIN_PARTNER);
        }
        if (!mappingRepository.findByPersonIdAndStatusIn(person.getId(), OPEN_STATUSES).isEmpty()) {
            throw new ApiException(ErrorCode.ALREADY_WITH_PARTNER);
        }
        // (partner, person) is unique: re-open a previously rejected / ended association
        DeliveryPartnerPersonMapping mapping = mappingRepository
                .findByPartnerIdAndPersonId(partner.getId(), person.getId())
                .orElseGet(() -> {
                    DeliveryPartnerPersonMapping m = new DeliveryPartnerPersonMapping();
                    m.setPartner(partner);
                    m.setPerson(person);
                    return m;
                });
        mapping.setStatus(PartnerPersonStatus.PENDING);
        mapping.setJoinedAt(null);
        mapping.setEndedAt(null);
        mapping = mappingRepository.save(mapping);
        log.info("Rider requested to join partner: personId={} partnerId={}", person.getId(), partner.getId());
        return mapping;
    }

    private DeliveryPartner approvedPartner(String partnerCode) {
        return partnerRepository.findByPartnerCode(partnerCode.trim().toUpperCase(Locale.ROOT))
                .filter(DeliveryPartner::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_PARTNER_CODE));
    }

    private void requireUniqueRegistration(VehicleRequest vehicle) {
        String registration = FleetMapper.normalizeRegistration(vehicle.registrationNumber());
        if (registration != null && vehicleRepository.existsByRegistrationNumber(registration)) {
            throw new ApiException(ErrorCode.VEHICLE_ALREADY_REGISTERED);
        }
    }

    private DeliveryPerson myPerson(UUID userId) {
        return personRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.DELIVERY_PERSON_NOT_FOUND));
    }

    private DeliveryPerson lockMyPerson(UUID userId) {
        DeliveryPerson person = myPerson(userId);
        return personRepository.findByIdForUpdate(person.getId()).orElseThrow();
    }
}

