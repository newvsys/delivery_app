package com.delivery.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Phone (OTP) verification settings bound from {@code app.phone-verification.*}.
 *
 * @param ttl               how long a verification stays usable (OTP entry + registration)
 * @param maxVerifyAttempts wrong OTP attempts allowed per verification
 * @param maxResends        OTP resends allowed per verification
 * @param maxSendsPerHour   new verifications allowed per phone number per hour
 */
@Validated
@ConfigurationProperties(prefix = "app.phone-verification")
public record PhoneVerificationProperties(
        @NotNull Duration ttl,
        @Min(1) int maxVerifyAttempts,
        @Min(0) int maxResends,
        @Min(1) int maxSendsPerHour) {
}

