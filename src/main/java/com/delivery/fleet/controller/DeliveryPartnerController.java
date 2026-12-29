package com.delivery.fleet.controller;

import com.delivery.auth.controller.AuthResponseWriter;
import com.delivery.auth.controller.ClientHeaders;
import com.delivery.auth.service.ClientContext;
import com.delivery.config.OpenApiConfig;
import com.delivery.fleet.dto.DeliveryPartnerProfileResponse;
import com.delivery.fleet.dto.DeliveryPartnerRegistrationRequest;
import com.delivery.fleet.dto.DeliveryPartnerRegistrationResponse;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.dto.PartnerDocumentRequest;
import com.delivery.fleet.dto.PartnerRiderResponse;
import com.delivery.fleet.dto.UpdatePartnerPersonStatusRequest;
import com.delivery.fleet.model.PartnerPersonStatus;
import com.delivery.fleet.service.DeliveryPartnerService;
import com.delivery.user.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/v1/delivery-partners")
@RequiredArgsConstructor
@Tag(name = "Delivery partners", description = "Delivery partner (company / fleet owner) registration and self-service")
public class DeliveryPartnerController {

    private final DeliveryPartnerService partnerService;
    private final AuthResponseWriter responseWriter;

    @Operation(summary = "Register a delivery partner (account + company + documents) and sign in",
            description = "Verify the contact person's phone first via /v1/phone-verification. "
                    + "The partner starts in PENDING until an administrator approves it.")
    @ClientHeaders
    @PostMapping("/register")
    public ResponseEntity<DeliveryPartnerRegistrationResponse> register(
            @Valid @RequestBody DeliveryPartnerRegistrationRequest request, HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        DeliveryPartnerService.Registration result = partnerService.register(request, client);
        return responseWriter.write(HttpStatus.CREATED, result.auth(), client,
                auth -> DeliveryPartnerRegistrationResponse.of(auth, result.partner()));
    }

    @Operation(summary = "Get the signed-in partner's profile",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('DELIVERY_PARTNER')")
    @GetMapping("/me")
    public DeliveryPartnerProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return partnerService.getMyProfile(userId(jwt));
    }

    @Operation(summary = "Add a business document",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('DELIVERY_PARTNER')")
    @PostMapping("/me/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse addDocument(@AuthenticationPrincipal Jwt jwt,
                                        @Valid @RequestBody PartnerDocumentRequest request) {
        return partnerService.addDocument(userId(jwt), request);
    }

    @Operation(summary = "List riders associated with / requesting to join the partner",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('DELIVERY_PARTNER')")
    @GetMapping("/me/riders")
    public PageResponse<PartnerRiderResponse> riders(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) PartnerPersonStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return partnerService.listRiders(userId(jwt), status, pageable);
    }

    @Operation(summary = "Approve (ACTIVE), reject (REJECTED) or remove (ENDED) a rider",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('DELIVERY_PARTNER')")
    @PatchMapping("/me/riders/{associationId}")
    public PartnerRiderResponse updateRider(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID associationId,
                                            @Valid @RequestBody UpdatePartnerPersonStatusRequest request) {
        return partnerService.updateRiderStatus(userId(jwt), associationId, request.status());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

