package com.delivery.dispatch.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

/** Rider's delivered orders and fees in [from, to). */
public record EarningsResponse(
        Instant from,
        Instant to,
        long deliveries,
        @Schema(description = "Sum of rider fees")
        BigDecimal totalPayout,
        @Schema(description = "Cash collected on cash-on-delivery orders (to be deposited)")
        BigDecimal cashCollected) {
}

