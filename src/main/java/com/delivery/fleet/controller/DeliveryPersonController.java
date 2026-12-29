package com.delivery.fleet.controller;

import com.delivery.auth.controller.AuthResponseWriter;
import com.delivery.auth.controller.ClientHeaders;
import com.delivery.auth.service.ClientContext;
import com.delivery.config.OpenApiConfig;
import com.delivery.fleet.dto.DeliveryPersonProfileResponse;
import com.delivery.fleet.dto.DeliveryPersonRegistrationRequest;
import com.delivery.fleet.dto.DeliveryPersonRegistrationResponse;
import com.delivery.fleet.dto.DirectDeliveryPersonRegistrationRequest;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.dto.JoinPartnerRequest;
import com.delivery.fleet.dto.PartnerAssociationResponse;
import com.delivery.fleet.dto.PersonDocumentRequest;
import com.delivery.fleet.dto.VehicleRequest;
import com.delivery.fleet.dto.VehicleResponse;
import com.delivery.fleet.service.DeliveryPersonService;
import com.delivery.storage.dto.FileReferenceRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/v1/delivery-persons")
@RequiredArgsConstructor
@Tag(name = "Delivery persons", description = "Rider registration and self-service")
public class DeliveryPersonController {

    private final DeliveryPersonService personService;
    private final AuthResponseWriter responseWriter;

    @Operation(summary = "Register a delivery person / rider (account + profile + vehicle + documents) and sign in",
            description = "Verify the phone first via /v1/phone-verification. Optionally send partnerCode to request "
                    + "to join a delivery partner. The rider starts in PENDING until an administrator approves.")
    @ClientHeaders
    @PostMapping("/register")
    public ResponseEntity<DeliveryPersonRegistrationResponse> register(
            @Valid @RequestBody DeliveryPersonRegistrationRequest request, HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        DeliveryPersonService.Registration result = personService.register(request, client);
        return responseWriter.write(HttpStatus.CREATED, result.auth(), client,
                auth -> DeliveryPersonRegistrationResponse.of(auth, result.deliveryPerson()));
    }

    @Operation(summary = "Register a direct delivery person (works for the platform, no delivery partner) and sign in",
            description = "Verify the phone first via /v1/phone-verification. A vehicle and bank account are required. "
                    + "The rider has engagementType DIRECT, can never join a delivery partner, and starts in "
                    + "PENDING until an administrator approves.")
    @ClientHeaders
    @PostMapping("/register/direct")
    public ResponseEntity<DeliveryPersonRegistrationResponse> registerDirect(
            @Valid @RequestBody DirectDeliveryPersonRegistrationRequest request, HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        DeliveryPersonService.Registration result = personService.registerDirect(request, client);
        return responseWriter.write(HttpStatus.CREATED, result.auth(), client,
                auth -> DeliveryPersonRegistrationResponse.of(auth, result.deliveryPerson()));
    }

    @Operation(summary = "Get the signed-in rider's profile (vehicles, documents, partners)",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('DELIVERY_PERSON')")
    @GetMapping("/me")
    public DeliveryPersonProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return personService.getMyProfile(userId(jwt));
    }

    @Operation(summary = "Add an identity / licence document",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('DELIVERY_PERSON')")
    @PostMapping("/me/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse addDocument(@AuthenticationPrincipal Jwt jwt,
                                        @Valid @RequestBody PersonDocumentRequest request) {
        return personService.addDocument(userId(jwt), request);
    }

    @Operation(summary = "Set / replace the profile photo",
            description = "Upload the image first via POST /v1/uploads (purpose PROFILE_PHOTO).",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('DELIVERY_PERSON')")
    @PutMapping("/me/profile-photo")
    public DeliveryPersonProfileResponse updateProfilePhoto(@AuthenticationPrincipal Jwt jwt,
                                                            @Valid @RequestBody FileReferenceRequest request) {
        return personService.updateProfilePhoto(userId(jwt), request.fileId());
    }

    @Operation(summary = "Add a vehicle",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('DELIVERY_PERSON')")
    @PostMapping("/me/vehicles")
    @ResponseStatus(HttpStatus.CREATED)
    public VehicleResponse addVehicle(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody VehicleRequest request) {
        return personService.addVehicle(userId(jwt), request);
    }

    @Operation(summary = "Request to join a delivery partner by its partner code",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('DELIVERY_PERSON')")
    @PostMapping("/me/partner")
    @ResponseStatus(HttpStatus.CREATED)
    public PartnerAssociationResponse joinPartner(@AuthenticationPrincipal Jwt jwt,
                                                  @Valid @RequestBody JoinPartnerRequest request) {
        return personService.joinPartner(userId(jwt), request.partnerCode());
    }

    @Operation(summary = "Leave the current partner or withdraw a pending join request",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('DELIVERY_PERSON')")
    @DeleteMapping("/me/partner")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leavePartner(@AuthenticationPrincipal Jwt jwt) {
        personService.leavePartner(userId(jwt));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
