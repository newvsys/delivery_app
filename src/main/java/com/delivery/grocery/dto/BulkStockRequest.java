package com.delivery.grocery.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Sets the stock on hand of many products at once (e.g. after a stock count or inward of a delivery). */
public record BulkStockRequest(
        @NotEmpty @Size(max = 200)
        List<@Valid @NotNull Item> items) {

    public record Item(
            @NotNull
            UUID productId,

            @Schema(example = "48")
            @NotNull @Min(0) @Max(1_000_000)
            Integer quantity) {
    }
}

