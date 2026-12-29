package com.delivery.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Sends one sample order e-mail to check the MSG91 setup / a template. */
public record TestEmailRequest(
        @Schema(example = "ops@example.com")
        @NotBlank @Email @Size(max = 254)
        String email,
        @Schema(description = "MSG91 template id; blank = customer status template (or delivered template if delivered=true)")
        @Size(max = 100)
        String templateId,
        @Schema(description = "Use the delivery confirmation template / sample data")
        boolean delivered) {
}

