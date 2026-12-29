package com.delivery.customer.controller;

import com.delivery.auth.controller.AuthResponseWriter;
import com.delivery.auth.controller.ClientHeaders;
import com.delivery.auth.service.ClientContext;
import com.delivery.config.OpenApiConfig;
import com.delivery.customer.dto.CustomerProfileResponse;
import com.delivery.customer.dto.CustomerRegistrationRequest;
import com.delivery.customer.dto.CustomerRegistrationResponse;
import com.delivery.customer.dto.CustomerResponse;
import com.delivery.customer.dto.UpdateCustomerRequest;
import com.delivery.customer.service.CustomerRegistrationResult;
import com.delivery.customer.service.CustomerRegistrationService;
import com.delivery.customer.service.CustomerService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/v1/customers")
@RequiredArgsConstructor
@Tag(name = "Customers", description = "Customer registration and profile")
public class CustomerController {

    private final CustomerRegistrationService registrationService;
    private final CustomerService customerService;
    private final AuthResponseWriter responseWriter;

    @Operation(summary = "Register a new customer (account + profile + optional first address) and sign in")
    @ClientHeaders
    @PostMapping("/register")
    public ResponseEntity<CustomerRegistrationResponse> register(@Valid @RequestBody CustomerRegistrationRequest request,
                                                                 HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        CustomerRegistrationResult result = registrationService.register(request, client);
        CustomerResponse customer = CustomerResponse.from(result.customer(), result.addresses());
        return responseWriter.write(HttpStatus.CREATED, result.auth(), client,
                auth -> CustomerRegistrationResponse.of(auth, customer));
    }

    @Operation(summary = "Get the signed-in customer's profile",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping("/me")
    public CustomerProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return customerService.getMyProfile(UUID.fromString(jwt.getSubject()));
    }

    @Operation(summary = "Update the signed-in customer's details (only fields that are sent are changed)",
            description = "Name, date of birth, gender, preferred language and marketing opt-in. "
                    + "Email and phone cannot be changed here.",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PreAuthorize("hasRole('CUSTOMER')")
    @PatchMapping("/me")
    public CustomerProfileResponse updateMe(@AuthenticationPrincipal Jwt jwt,
                                            @Valid @RequestBody UpdateCustomerRequest request) {
        return customerService.updateMyProfile(UUID.fromString(jwt.getSubject()), request);
    }
}

