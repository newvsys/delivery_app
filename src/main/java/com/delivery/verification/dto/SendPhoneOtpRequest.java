package com.delivery.verification.dto;

import com.delivery.common.validation.PhoneNumber;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record SendPhoneOtpRequest(
        @Schema(description = "Mobile number; +91 is added if no country code is given",
                example = "9876543210")
        @NotBlank
        @PhoneNumber
        String phone) {
}

