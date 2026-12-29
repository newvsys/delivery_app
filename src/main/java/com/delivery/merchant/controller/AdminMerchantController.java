package com.delivery.merchant.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.fleet.dto.DocumentDecisionRequest;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.fleet.dto.VerificationDecisionRequest;
import com.delivery.fleet.model.VerificationStatus;
import com.delivery.merchant.dto.FoodVendorProfileResponse;
import com.delivery.merchant.dto.FulfilmentCenterProfileResponse;
import com.delivery.merchant.service.MerchantAdminService;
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

/** Admin review (KYC) of food vendors and grocery fulfilment centers. */
@RestController
@RequestMapping("/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Admin - Food vendors & fulfilment centers")
public class AdminMerchantController {

    private final MerchantAdminService adminService;

    // ---------------------------------------------------------------- food vendors

    @Operation(summary = "List food vendors, optionally by verification status")
    @GetMapping("/food-vendors")
    public PageResponse<FoodVendorProfileResponse> vendors(
            @RequestParam(required = false) VerificationStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return adminService.listVendors(status, pageable);
    }

    @Operation(summary = "Get a food vendor")
    @GetMapping("/food-vendors/{vendorId}")
    public FoodVendorProfileResponse vendor(@PathVariable UUID vendorId) {
        return adminService.getVendor(vendorId);
    }

    @Operation(summary = "Approve / reject / suspend a food vendor (ACTIVE requires all documents reviewed; anything but ACTIVE stops new orders)")
    @PatchMapping("/food-vendors/{vendorId}/verification")
    public FoodVendorProfileResponse decideVendor(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID vendorId,
                                                  @Valid @RequestBody VerificationDecisionRequest request) {
        return adminService.decideVendor(adminId(jwt), vendorId, request);
    }

    @Operation(summary = "Verify or reject a food vendor document")
    @PatchMapping("/food-vendors/{vendorId}/documents/{documentId}")
    public DocumentResponse decideVendorDocument(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID vendorId,
                                                 @PathVariable UUID documentId,
                                                 @Valid @RequestBody DocumentDecisionRequest request) {
        return adminService.decideVendorDocument(adminId(jwt), vendorId, documentId, request);
    }

    // ---------------------------------------------------------------- fulfilment centers

    @Operation(summary = "List grocery fulfilment centers, optionally by verification status")
    @GetMapping("/fulfilment-centers")
    public PageResponse<FulfilmentCenterProfileResponse> centers(
            @RequestParam(required = false) VerificationStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return adminService.listCenters(status, pageable);
    }

    @Operation(summary = "Get a grocery fulfilment center")
    @GetMapping("/fulfilment-centers/{centerId}")
    public FulfilmentCenterProfileResponse center(@PathVariable UUID centerId) {
        return adminService.getCenter(centerId);
    }

    @Operation(summary = "Approve / reject / suspend a fulfilment center (ACTIVE requires all documents reviewed; anything but ACTIVE stops new orders)")
    @PatchMapping("/fulfilment-centers/{centerId}/verification")
    public FulfilmentCenterProfileResponse decideCenter(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID centerId,
                                                        @Valid @RequestBody VerificationDecisionRequest request) {
        return adminService.decideCenter(adminId(jwt), centerId, request);
    }

    @Operation(summary = "Verify or reject a fulfilment center document")
    @PatchMapping("/fulfilment-centers/{centerId}/documents/{documentId}")
    public DocumentResponse decideCenterDocument(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID centerId,
                                                 @PathVariable UUID documentId,
                                                 @Valid @RequestBody DocumentDecisionRequest request) {
        return adminService.decideCenterDocument(adminId(jwt), centerId, documentId, request);
    }

    private static UUID adminId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

