package com.delivery.verification.controller;

import com.delivery.verification.dto.PhoneVerificationResponse;
import com.delivery.verification.dto.ResendPhoneOtpRequest;
import com.delivery.verification.dto.SendPhoneOtpRequest;
import com.delivery.verification.dto.VerifyPhoneOtpRequest;
import com.delivery.verification.service.PhoneVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public endpoints used by registration forms (customer, delivery partner, delivery person) to verify the
 * mobile number before submitting it. Available under /v1/phone-verification and, for backwards
 * compatibility, /v1/customers/phone-verification.
 */
@RestController
@RequestMapping({"/v1/phone-verification", "/v1/customers/phone-verification"})
@RequiredArgsConstructor
@Tag(name = "Phone verification", description = "OTP verification of mobile numbers before registration")
public class PhoneVerificationController {

    private final PhoneVerificationService phoneVerificationService;

    @Operation(summary = "Send an OTP to the mobile number (step 1 of customer registration)")
    @PostMapping("/send")
    @ResponseStatus(HttpStatus.CREATED)
    public PhoneVerificationResponse send(@Valid @RequestBody SendPhoneOtpRequest request) {
        return PhoneVerificationResponse.from(phoneVerificationService.send(request.phone()));
    }

    @Operation(summary = "Resend the OTP of a pending phone verification")
    @PostMapping("/resend")
    public PhoneVerificationResponse resend(@Valid @RequestBody ResendPhoneOtpRequest request) {
        return PhoneVerificationResponse.from(phoneVerificationService.resend(request.verificationId()));
    }

    @Operation(summary = "Verify the OTP; on success pass verificationId as phoneVerificationId to /v1/customers/register")
    @PostMapping("/verify")
    public PhoneVerificationResponse verify(@Valid @RequestBody VerifyPhoneOtpRequest request) {
        return PhoneVerificationResponse.from(
                phoneVerificationService.verify(request.verificationId(), request.otp()));
    }
}

