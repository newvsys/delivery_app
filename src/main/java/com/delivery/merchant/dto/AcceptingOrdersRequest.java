package com.delivery.merchant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Open / close the store for new orders (only allowed once approved). */
public record AcceptingOrdersRequest(
        @Schema(example = "true")
        @NotNull
        Boolean acceptingOrders) {
}

