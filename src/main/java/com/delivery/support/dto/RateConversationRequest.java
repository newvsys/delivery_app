package com.delivery.support.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Customer satisfaction rating of a resolved / closed conversation. */
public record RateConversationRequest(@NotNull @Min(1) @Max(5) Integer rating, @Size(max = 500) String comment) {
}

