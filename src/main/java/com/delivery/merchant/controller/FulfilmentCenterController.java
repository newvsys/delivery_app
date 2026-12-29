package com.delivery.merchant.controller;

import com.delivery.auth.controller.AuthResponseWriter;
import com.delivery.auth.controller.ClientHeaders;
import com.delivery.auth.service.ClientContext;
import com.delivery.config.OpenApiConfig;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.merchant.dto.AcceptingOrdersRequest;
import com.delivery.merchant.dto.FulfilmentCenterProfileResponse;
import com.delivery.merchant.dto.FulfilmentCenterRegistrationRequest;
import com.delivery.merchant.dto.FulfilmentCenterRegistrationResponse;
import com.delivery.merchant.dto.MerchantDocumentRequest;
import com.delivery.merchant.dto.UpdateFulfilmentCenterSettingsRequest;
import com.delivery.merchant.service.FulfilmentCenterService;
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
@RequestMapping("/v1/fulfilment-centers")
@RequiredArgsConstructor
@Tag(name = "Grocery fulfilment centers", description = "Instant grocery: dark store registration and self-service")
public class FulfilmentCenterController {

    private final FulfilmentCenterService centerService;
    private final AuthResponseWriter responseWriter;

    @Operation(summary = "Register a grocery fulfilment center / dark store (account + center + licences + documents) and sign in",
            description = "Verify the center manager's phone first via /v1/phone-verification. The center starts in "
                    + "PENDING and not accepting orders until an administrator approves it.")
    @ClientHeaders
    @PostMapping("/register")
    public ResponseEntity<FulfilmentCenterRegistrationResponse> register(
            @Valid @RequestBody FulfilmentCenterRegistrationRequest request, HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        FulfilmentCenterService.Registration result = centerService.register(request, client);
        return responseWriter.write(HttpStatus.CREATED, result.auth(), client,
                auth -> FulfilmentCenterRegistrationResponse.of(auth, result.center()));
    }

    @Operation(summary = "Get the signed-in fulfilment center's profile",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('FULFILMENT_CENTER')")
    @GetMapping("/me")
    public FulfilmentCenterProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return centerService.getMyProfile(userId(jwt));
    }

    @Operation(summary = "Add a licence / business document",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('FULFILMENT_CENTER')")
    @PostMapping("/me/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse addDocument(@AuthenticationPrincipal Jwt jwt,
                                        @Valid @RequestBody MerchantDocumentRequest request) {
        return centerService.addDocument(userId(jwt), request);
    }

    @Operation(summary = "Set / replace the center photo",
            description = "Upload the image first via POST /v1/uploads (purpose BUSINESS_IMAGE).",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('FULFILMENT_CENTER')")
    @PutMapping("/me/image")
    public FulfilmentCenterProfileResponse updateImage(@AuthenticationPrincipal Jwt jwt,
                                                       @Valid @RequestBody FileReferenceRequest request) {
        return centerService.updateImage(userId(jwt), request.fileId());
    }

    @Operation(summary = "Update operational settings (name, delivery radius, storage, dispatch time, capacity, hours)",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('FULFILMENT_CENTER')")
    @PutMapping("/me/settings")
    public FulfilmentCenterProfileResponse updateSettings(@AuthenticationPrincipal Jwt jwt,
                                                          @Valid @RequestBody UpdateFulfilmentCenterSettingsRequest request) {
        return centerService.updateSettings(userId(jwt), request);
    }

    @Operation(summary = "Open / close the center for new orders (opening requires approval)",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('FULFILMENT_CENTER')")
    @PatchMapping("/me/accepting-orders")
    public FulfilmentCenterProfileResponse acceptingOrders(@AuthenticationPrincipal Jwt jwt,
                                                           @Valid @RequestBody AcceptingOrdersRequest request) {
        return centerService.setAcceptingOrders(userId(jwt), request.acceptingOrders());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

