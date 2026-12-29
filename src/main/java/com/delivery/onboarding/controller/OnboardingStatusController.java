package com.delivery.onboarding.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.onboarding.dto.OnboardingStatusResponse;
import com.delivery.onboarding.dto.PendingReviewSummaryResponse;
import com.delivery.onboarding.service.OnboardingStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Onboarding status. Delivery partners, riders, food vendors and fulfilment centers start PENDING after
 * registration; they can sign in and check their status here, and can operate only once an administrator has
 * made them ACTIVE.
 */
@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Onboarding status", description = "Approval status of delivery partners, riders, food vendors and fulfilment centers")
public class OnboardingStatusController {

    private final OnboardingStatusService statusService;

    @Operation(summary = "Get the signed-in account's onboarding / approval status",
            description = "PENDING: waiting for admin review. ACTIVE: approved, can operate. REJECTED: see the note, "
                    + "upload corrected documents to request another review. SUSPENDED: blocked by an administrator.")
    @PreAuthorize("hasAnyRole('DELIVERY_PARTNER', 'DELIVERY_PERSON', 'FOOD_VENDOR', 'FULFILMENT_CENTER')")
    @GetMapping("/v1/me/onboarding-status")
    public OnboardingStatusResponse myStatus(@AuthenticationPrincipal Jwt jwt) {
        return statusService.statusOf(UUID.fromString(jwt.getSubject()));
    }

    @Operation(summary = "Admin: number of registrations waiting for review (status PENDING)",
            description = "Use GET /v1/admin/{delivery-partners|delivery-persons|food-vendors|fulfilment-centers}?status=PENDING "
                    + "to list them, review details and documents, verify each document, then set status ACTIVE.")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/v1/admin/onboarding/pending-summary")
    public PendingReviewSummaryResponse pendingSummary() {
        return statusService.pendingReviewSummary();
    }
}

