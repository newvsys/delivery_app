package com.delivery.grocery.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Set the stock on hand ({@code quantity}) or change it by a delta ({@code adjustBy}, e.g. +24 received, -2 damaged). */
public record StockUpdateRequest(
        @Schema(description = "New stock on hand", example = "120")
        @Min(0) @Max(1_000_000)
        Integer quantity,

        @Schema(description = "Change to the stock on hand; the result must not be negative", example = "24")
        @Min(-1_000_000) @Max(1_000_000)
        Integer adjustBy) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "exactly one of quantity or adjustBy is required")
    public boolean isExactlyOneGiven() {
        return (quantity == null) != (adjustBy == null);
    }
}

