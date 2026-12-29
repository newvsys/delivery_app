package com.delivery.fleet.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.fleet.dto.DeliveryPartnerProfileResponse;
import com.delivery.fleet.dto.DeliveryPersonProfileResponse;
import com.delivery.fleet.dto.DocumentDecisionRequest;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.dto.VerificationDecisionRequest;
import com.delivery.fleet.model.EngagementType;
import com.delivery.fleet.model.VerificationStatus;
import com.delivery.fleet.service.FleetAdminService;
import com.delivery.user.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Admin review (KYC) of delivery partners and delivery persons. */
@RestController
@RequestMapping("/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Admin - Delivery partners & persons")
public class AdminFleetController {

    private final FleetAdminService adminService;

    @Operation(summary = "List delivery partners, optionally by verification status")
    @GetMapping("/delivery-partners")
    public PageResponse<DeliveryPartnerProfileResponse> partners(
            @RequestParam(required = false) VerificationStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return adminService.listPartners(status, pageable);
    }

    @Operation(summary = "Get a delivery partner")
    @GetMapping("/delivery-partners/{partnerId}")
    public DeliveryPartnerProfileResponse partner(@PathVariable UUID partnerId) {
        return adminService.getPartner(partnerId);
    }

    @Operation(summary = "Approve (ACTIVE) / reject / suspend a delivery partner (activation requires all documents reviewed, at least one verified)")
    @PatchMapping("/delivery-partners/{partnerId}/verification")
    public DeliveryPartnerProfileResponse decidePartner(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID partnerId,
                                                        @Valid @RequestBody VerificationDecisionRequest request) {
        return adminService.decidePartner(adminId(jwt), partnerId, request);
    }

    @Operation(summary = "Verify or reject a delivery partner document")
    @PatchMapping("/delivery-partners/{partnerId}/documents/{documentId}")
    public DocumentResponse decidePartnerDocument(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID partnerId,
                                                  @PathVariable UUID documentId,
                                                  @Valid @RequestBody DocumentDecisionRequest request) {
        return adminService.decidePartnerDocument(adminId(jwt), partnerId, documentId, request);
    }

    @Operation(summary = "List delivery persons, optionally by verification status and engagement type (DIRECT / PARTNER)")
    @GetMapping("/delivery-persons")
    public PageResponse<DeliveryPersonProfileResponse> persons(
            @RequestParam(required = false) VerificationStatus status,
            @RequestParam(required = false) EngagementType engagementType,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return adminService.listPersons(status, engagementType, pageable);
    }

    @Operation(summary = "Get a delivery person")
    @GetMapping("/delivery-persons/{personId}")
    public DeliveryPersonProfileResponse person(@PathVariable UUID personId) {
        return adminService.getPerson(personId);
    }

    @Operation(summary = "Approve (ACTIVE) / reject / suspend a delivery person (activation requires all documents reviewed; also activates pending vehicles)")
    @PatchMapping("/delivery-persons/{personId}/verification")
    public DeliveryPersonProfileResponse decidePerson(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID personId,
                                                      @Valid @RequestBody VerificationDecisionRequest request) {
        return adminService.decidePerson(adminId(jwt), personId, request);
    }

    @Operation(summary = "Verify or reject a delivery person document")
    @PatchMapping("/delivery-persons/{personId}/documents/{documentId}")
    public DocumentResponse decidePersonDocument(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID personId,
                                                 @PathVariable UUID documentId,
                                                 @Valid @RequestBody DocumentDecisionRequest request) {
        return adminService.decidePersonDocument(adminId(jwt), personId, documentId, request);
    }

    private static UUID adminId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

