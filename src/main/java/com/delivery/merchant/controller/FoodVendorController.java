package com.delivery.merchant.controller;

import com.delivery.auth.controller.AuthResponseWriter;
import com.delivery.auth.controller.ClientHeaders;
import com.delivery.auth.service.ClientContext;
import com.delivery.config.OpenApiConfig;
import com.delivery.fleet.dto.DocumentResponse;
import com.delivery.merchant.dto.AcceptingOrdersRequest;
import com.delivery.merchant.dto.FoodVendorImagesRequest;
import com.delivery.merchant.dto.FoodVendorProfileResponse;
import com.delivery.merchant.dto.FoodVendorRegistrationRequest;
import com.delivery.merchant.dto.FoodVendorRegistrationResponse;
import com.delivery.merchant.dto.MerchantDocumentRequest;
import com.delivery.merchant.dto.UpdateFoodVendorOutletRequest;
import com.delivery.merchant.service.FoodVendorService;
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
@RequestMapping("/v1/food-vendors")
@RequiredArgsConstructor
@Tag(name = "Food vendors", description = "Food delivery: restaurant / cloud kitchen registration and self-service")
public class FoodVendorController {

    private final FoodVendorService vendorService;
    private final AuthResponseWriter responseWriter;

    @Operation(summary = "Register a food vendor outlet (account + outlet + licences + documents) and sign in",
            description = "Verify the owner's phone first via /v1/phone-verification. The outlet starts in "
                    + "PENDING and not accepting orders until an administrator approves it.")
    @ClientHeaders
    @PostMapping("/register")
    public ResponseEntity<FoodVendorRegistrationResponse> register(
            @Valid @RequestBody FoodVendorRegistrationRequest request, HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        FoodVendorService.Registration result = vendorService.register(request, client);
        return responseWriter.write(HttpStatus.CREATED, result.auth(), client,
                auth -> FoodVendorRegistrationResponse.of(auth, result.vendor()));
    }

    @Operation(summary = "Get the signed-in food vendor's profile",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('FOOD_VENDOR')")
    @GetMapping("/me")
    public FoodVendorProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return vendorService.getMyProfile(userId(jwt));
    }

    @Operation(summary = "Add a licence / business document",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('FOOD_VENDOR')")
    @PostMapping("/me/documents")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse addDocument(@AuthenticationPrincipal Jwt jwt,
                                        @Valid @RequestBody MerchantDocumentRequest request) {
        return vendorService.addDocument(userId(jwt), request);
    }

    @Operation(summary = "Set / replace the logo and / or cover image",
            description = "Upload the image first via POST /v1/uploads (purpose BUSINESS_LOGO or BUSINESS_IMAGE).",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('FOOD_VENDOR')")
    @PutMapping("/me/images")
    public FoodVendorProfileResponse updateImages(@AuthenticationPrincipal Jwt jwt,
                                                  @Valid @RequestBody FoodVendorImagesRequest request) {
        return vendorService.updateImages(userId(jwt), request);
    }

    @Operation(summary = "Update the outlet settings shown to customers (name, cuisines, timings, charges)",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('FOOD_VENDOR')")
    @PutMapping("/me/outlet")
    public FoodVendorProfileResponse updateOutlet(@AuthenticationPrincipal Jwt jwt,
                                                  @Valid @RequestBody UpdateFoodVendorOutletRequest request) {
        return vendorService.updateOutlet(userId(jwt), request);
    }

    @Operation(summary = "Open / close the outlet for new orders (opening requires approval)",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('FOOD_VENDOR')")
    @PatchMapping("/me/accepting-orders")
    public FoodVendorProfileResponse acceptingOrders(@AuthenticationPrincipal Jwt jwt,
                                                     @Valid @RequestBody AcceptingOrdersRequest request) {
        return vendorService.setAcceptingOrders(userId(jwt), request.acceptingOrders());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

