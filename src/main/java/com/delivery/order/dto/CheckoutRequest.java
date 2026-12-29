package com.delivery.order.dto;

import com.delivery.order.model.PaymentMethod;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Places an order for the current cart. Deliver either to a saved address ({@code addressId}) or to the device's
 * current location ({@code deliveryLocation}) - exactly one of them.
 */
public record CheckoutRequest(
        @Schema(description = "Saved delivery address (must have a location within the delivery radius). "
                + "Omit when ordering to the current location.")
        UUID addressId,

        @Schema(description = "Deliver to the current (GPS) location instead of a saved address")
        @Valid
        DeliveryLocationRequest deliveryLocation,

        @Schema(example = "ONLINE")
        @NotNull
        PaymentMethod paymentMethod,

        @Schema(example = "Please ring the bell")
        @Size(max = 300)
        String customerNote) {

    /** Backwards compatible constructor: saved address only. */
    public CheckoutRequest(UUID addressId, PaymentMethod paymentMethod, String customerNote) {
        this(addressId, null, paymentMethod, customerNote);
    }

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "Send either addressId or deliveryLocation (exactly one)")
    public boolean isDeliveryTargetValid() {
        return (addressId == null) != (deliveryLocation == null);
    }
}

