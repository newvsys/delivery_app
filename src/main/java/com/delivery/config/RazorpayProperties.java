package com.delivery.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Razorpay settings bound from {@code app.razorpay.*}.
 * Secrets (key secret / webhook secret) must come from the environment, never from source control.
 *
 * @param keyId         public key id handed to the checkout (rzp_test_... / rzp_live_...)
 * @param keySecret     API key secret; signs payment callbacks
 * @param webhookSecret secret configured for the webhook in the Razorpay dashboard; blank disables the webhook
 * @param currency      ISO currency of all payments, e.g. INR
 * @param merchantName  name shown in the Razorpay checkout
 */
@Validated
@ConfigurationProperties(prefix = "app.razorpay")
public record RazorpayProperties(
        @NotBlank String keyId,
        @NotBlank String keySecret,
        String webhookSecret,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
        @NotBlank String merchantName) {

    public boolean webhookEnabled() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }

    /** Never leak the secrets into logs. */
    @Override
    public String toString() {
        return "RazorpayProperties[keyId=" + keyId + ", currency=" + currency + ", keySecret=***, webhookSecret=***]";
    }
}

