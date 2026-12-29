package com.delivery.customer.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.customer.dto.AddressRequest;
import com.delivery.customer.dto.AddressResponse;
import com.delivery.customer.service.CustomerAddressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Delivery addresses of the signed-in customer. Exactly one address is primary ({@code isDefault=true}).
 */
@RestController
@RequestMapping("/v1/customers/me/addresses")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CUSTOMER')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Customer addresses", description = "Manage the signed-in customer's delivery addresses")
public class CustomerAddressController {

    private final CustomerAddressService addressService;

    @Operation(summary = "List addresses (primary first, then oldest first)")
    @GetMapping
    public List<AddressResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return addressService.list(userId(jwt));
    }

    @Operation(summary = "Get one address")
    @GetMapping("/{addressId}")
    public AddressResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID addressId) {
        return addressService.get(userId(jwt), addressId);
    }

    @Operation(summary = "Add an address",
            description = "The first address is always primary. Send isDefault=true to make a new address primary.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AddressResponse add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddressRequest request) {
        return addressService.add(userId(jwt), request);
    }

    @Operation(summary = "Update (replace) an address",
            description = "All address fields are replaced. isDefault=true makes it primary; "
                    + "false/omitted keeps the current primary status.")
    @PutMapping("/{addressId}")
    public AddressResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID addressId,
                                  @Valid @RequestBody AddressRequest request) {
        return addressService.update(userId(jwt), addressId, request);
    }

    @Operation(summary = "Make an address the primary address")
    @PatchMapping("/{addressId}/default")
    public AddressResponse setDefault(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID addressId) {
        return addressService.setDefault(userId(jwt), addressId);
    }

    @Operation(summary = "Delete an address",
            description = "If the primary address is deleted, the oldest remaining address becomes primary.")
    @DeleteMapping("/{addressId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID addressId) {
        addressService.delete(userId(jwt), addressId);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

